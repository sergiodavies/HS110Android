// SPDX-FileCopyrightText: 2026 Sergio Davies <sergio.davies@gmail.com>
// SPDX-License-Identifier: CC-BY-NC-SA-4.0
package io.github.sergiodavies.hs110plugs

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

/** What the UI shows for one plug. */
data class PlugUi(
    val config: PlugConfig,
    /** null until the first poll has answered. */
    val status: PlugStatus? = null,
    val busy: Boolean = false,
    /** Energy meter reading when this on-period was first seen (Wh), null = none. */
    val baseWh: Double? = null,
    val baseTime: Long = 0,
    /** Switch-on time from the plug's on_time counter, 0 = unknown. */
    val onSince: Long = 0,
    val timerActive: Boolean = false,
    /** When the countdown fires (ms since epoch), 0 = unknown. */
    val timerEnd: Long = 0,
    /** End time of the countdown this app last set, used if the plug does not report it. */
    val localEnd: Long = 0,
) {
    val ok get() = status?.ok == true
    val on get() = status?.on == true
}

enum class Action { ON, OFF, TIMER }

data class Pending(val index: Int, val action: Action, val seconds: Int)

class PlugsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)

    private val _plugs = MutableStateFlow<List<PlugUi>>(emptyList())
    val plugs: StateFlow<List<PlugUi>> = _plugs.asStateFlow()

    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending.asStateFlow()

    private val _pollSeconds = MutableStateFlow(store.pollSeconds)
    val pollSeconds: StateFlow<Int> = _pollSeconds.asStateFlow()

    init {
        reload()
    }

    val configs: List<PlugConfig> get() = _plugs.value.map { it.config }

    private fun reload() {
        val old = _plugs.value.associateBy { it.config.address }
        _plugs.value = store.loadPlugs().map { c ->
            old[c.address]?.copy(config = c, busy = false) ?: PlugUi(c)
        }
        _pollSeconds.value = store.pollSeconds
        _pending.value = null
    }

    fun saveSettings(list: List<PlugConfig>, pollSeconds: Int) {
        store.savePlugs(list)
        store.pollSeconds = pollSeconds
        reload()
        viewModelScope.launch { refresh() }
    }

    /** Runs while the app is visible (started from MainActivity with repeatOnLifecycle). */
    suspend fun pollLoop() {
        while (true) {
            refresh()
            delay(_pollSeconds.value * 1000L)
        }
    }

    suspend fun refresh() {
        val ips = _plugs.value.map { it.config.address.trim() }.filter(::validAddress).distinct()
        if (ips.isEmpty()) return
        Hs110Client.statusAll(ips).forEach { apply(it, clearBusy = false) }
    }

    // ---------- actions ----------
    /**
     * ON: switch on, [seconds] > 0 arms the plug's off-countdown.
     * OFF: switch off (clears any countdown).
     * TIMER: on a running plug, switch off after [seconds] (0 cancels the timer);
     *        on a plug that is off it means "on for [seconds]".
     */
    fun request(index: Int, action: Action, seconds: Int) {
        val p = _plugs.value.getOrNull(index) ?: return
        val a = if (action == Action.TIMER && !p.on && seconds > 0) Action.ON else action
        val needConfirm = when (a) {
            Action.ON -> p.config.confirmOn
            Action.OFF -> p.config.confirmOff
            Action.TIMER -> seconds > 0 && p.config.confirmOff
        }
        if (needConfirm) _pending.value = Pending(index, a, seconds)
        else perform(index, a, seconds)
    }

    fun confirm() {
        val p = _pending.value ?: return
        _pending.value = null
        perform(p.index, p.action, p.seconds)
    }

    fun cancelPending() {
        _pending.value = null
    }

    private fun perform(index: Int, action: Action, seconds: Int) {
        val p = _plugs.value.getOrNull(index) ?: return
        val ip = p.config.address.trim()
        if (!validAddress(ip)) return
        val now = System.currentTimeMillis()
        _plugs.update { list ->
            list.mapIndexed { i, x ->
                if (i == index) x.copy(busy = true, localEnd = if (seconds > 0) now + seconds * 1000L else 0)
                else x
            }
        }
        viewModelScope.launch {
            val st = when (action) {
                Action.ON -> Hs110Client.switchOn(ip, seconds)
                Action.OFF -> Hs110Client.switchOff(ip)
                Action.TIMER -> Hs110Client.setTimer(ip, seconds)
            }
            apply(st, clearBusy = true)
        }
    }

    // ---------- merging a status reply into the UI state ----------
    private fun apply(st: PlugStatus, clearBusy: Boolean) {
        val now = System.currentTimeMillis()
        _plugs.update { list ->
            list.map { p ->
                if (p.config.address.trim() != st.address) return@map p

                val onSince = if (st.ok && st.on && st.onTimeSec != null) now - st.onTimeSec * 1000 else 0L
                var baseWh = p.baseWh
                var baseTime = p.baseTime
                if (st.ok && st.on) {
                    // new baseline when first seen on, or when on_time shows the plug was
                    // switched off and on again between two polls
                    val restarted = onSince > 0 && baseWh != null && onSince > baseTime + 2000
                    if (!p.on || baseWh == null || restarted) {
                        val saved = store.loadBaseline(st.address)
                        val sameOnPeriod = saved != null && onSince > 0 &&
                            abs(saved.onSince - onSince) < 10_000 &&
                            st.energyWh != null && saved.baseWh <= st.energyWh
                        if (sameOnPeriod && !restarted) {
                            baseWh = saved!!.baseWh
                            baseTime = saved.baseTime
                        } else {
                            baseWh = st.energyWh
                            baseTime = now
                            if (st.energyWh != null)
                                store.saveBaseline(st.address, Baseline(st.energyWh, now, onSince))
                        }
                    }
                } else if (st.ok) {
                    baseWh = null
                    store.clearBaseline(st.address)
                }

                val cd = st.countdown
                val timerEnd = when {
                    cd == null -> 0L
                    cd.remain != null -> now + cd.remain * 1000L
                    p.localEnd > now -> p.localEnd
                    else -> 0L
                }
                p.copy(
                    status = st,
                    busy = if (clearBusy) false else p.busy,
                    baseWh = baseWh,
                    baseTime = baseTime,
                    onSince = onSince,
                    timerActive = cd != null,
                    timerEnd = timerEnd,
                )
            }
        }
    }
}
