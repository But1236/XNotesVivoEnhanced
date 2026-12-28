package com.xnotes.platform

import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.PointF
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vivo.bluetoothpen.IBluetoothPenCallback
import com.vivo.bluetoothpen.OnPenBatteryListener
import com.vivo.bluetoothpen.OnPenConnectListener
import com.vivo.bluetoothpen.OnPenStateListener
import com.vivo.penengine.impl.VivoAlgorithmManagerImpl
import com.vivo.penengine.impl.VivoStylusGestureManagerImpl
import com.vivo.penengine.impl.VivoStylusManagerImpl

/**
 * Live observable status of the connected vivo Pencil, updated by [VivoPenBridge].
 * Used by the toolbar Home button battery ring and Settings -> Stylus.
 */
object VivoPenStatus {
    var connected by mutableStateOf(false)
        internal set
    var penName by mutableStateOf("")
        internal set
    var batteryLevel by mutableIntStateOf(-1)
        internal set
    var charging by mutableStateOf(false)
        internal set
    var firmwareVersion by mutableStateOf("")
        internal set
    var softwareVersion by mutableStateOf("")
        internal set
}

/**
 * Bridges vivo's official PenEngine SDK (vivo:penengine-simplify:1.0.0.12) to xnotes:
 * - Double-tap / primary / secondary clicks via [VivoStylusGestureManagerImpl]
 * - Hardware writing vibration via [VivoStylusManagerImpl]
 * - Real-time low-latency stroke prediction via [VivoAlgorithmManagerImpl]
 * - Battery, charging, connection, and firmware status via [IBluetoothPenCallback]
 */
class VivoPenBridge(
    private val activity: Activity,
    private val onGesture: (gestureType: Int) -> Boolean,
    private val onFilmState: (state: Int) -> Boolean = { false },
) {
    private val appContext = activity.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var attached = false
    private var rawBound = false
    private var penService: IBluetoothPenCallback? = null
    private var stylusManager: VivoStylusManagerImpl? = null
    private var algorithmManager: VivoAlgorithmManagerImpl? = null
    private var writingVibrateActive = false

    private val gestureCallback = VivoStylusGestureManagerImpl.OnGestureCallback { gestureType ->
        onGesture(gestureType)
    }

    private val rawPenStateListener = object : OnPenStateListener.Stub() {
        override fun onFilmStateChange(state: Int) {
            mainHandler.post { onFilmState(state) }
        }

        override fun onPressureStateChange(state: Int) = Unit
        override fun onPressureLevelChange(level: Int) = Unit
        override fun onWorkModeChange(mode: Int) = Unit
        override fun onShakeStateChange(state: Int) = Unit
        override fun onMotorModeChange(mode: Int) = Unit
        override fun onSoftwareVersionChange(version: String?) {
            mainHandler.post { if (!version.isNullOrEmpty()) VivoPenStatus.softwareVersion = version }
        }

        override fun onIMUModeChange(mode: Int) = Unit
        override fun onIMUCoordinateChange(x: Int, y: Int) = Unit
    }

    private val batteryListener = object : OnPenBatteryListener.Stub() {
        override fun onBatteryChange(device: BluetoothDevice?, level: Int, chargeState: Int) {
            mainHandler.post {
                if (level in 0..100) VivoPenStatus.batteryLevel = level
                VivoPenStatus.charging = chargeState == 1
                VivoPenStatus.connected = true
            }
        }
    }

    private val connectListener = object : OnPenConnectListener.Stub() {
        override fun onConnected(address: String?) {
            mainHandler.post { refreshStatusFromService(penService) }
        }

        override fun onDisConnected(address: String?) {
            mainHandler.post {
                VivoPenStatus.connected = false
                VivoPenStatus.batteryLevel = -1
                VivoPenStatus.charging = false
            }
        }

        override fun onConnecting(address: String?) = Unit
        override fun onConnectFailed(address: String?) = Unit
    }

    private val rawConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            runCatching {
                val cb = IBluetoothPenCallback.Stub.asInterface(service)
                penService = cb
                cb?.registerPenStateListener(rawPenStateListener)
                cb?.registerPenBatteryListener(batteryListener)
                cb?.registerConnectListener(connectListener)
                refreshStatusFromService(cb)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            penService = null
            mainHandler.post {
                VivoPenStatus.connected = false
            }
        }
    }

    private fun refreshStatusFromService(cb: IBluetoothPenCallback?) {
        if (cb == null) return
        runCatching {
            val name = cb.penName.orEmpty()
            val battery = cb.batteryLevel
            val charge = cb.chargeState
            val fw = cb.firmwareVersion.orEmpty()
            val sw = cb.softWareVersion.orEmpty()
            val bonded = cb.hasPenBonded()
            mainHandler.post {
                if (name.isNotEmpty()) VivoPenStatus.penName = name
                if (battery in 0..100) VivoPenStatus.batteryLevel = battery
                VivoPenStatus.charging = charge == 1
                VivoPenStatus.connected = bonded && (battery in 0..100 || name.isNotEmpty())
                if (fw.isNotEmpty()) VivoPenStatus.firmwareVersion = fw
                if (sw.isNotEmpty()) VivoPenStatus.softwareVersion = sw
            }
        }
    }

    fun attach() {
        if (attached) return
        attached = true
        runCatching {
            val mgr = VivoStylusGestureManagerImpl.getInstance(appContext)
            mgr.registerLifecycle(activity)
            mgr.registerGestureCallback(gestureCallback)
        }
        runCatching {
            stylusManager = VivoStylusManagerImpl.getInstance(appContext).also { it.init() }
        }
        runCatching {
            algorithmManager = VivoAlgorithmManagerImpl(appContext)
        }
        runCatching {
            val intent = Intent().apply {
                `package` = "com.vivo.penwrite"
                action = "com.vivo.bluetoothpen.service.BluetoothPenService"
            }
            rawBound = appContext.bindService(intent, rawConnection, Context.BIND_AUTO_CREATE)
        }
    }

    /** Returns the vivo-predicted next stylus point in screen coordinates, or null if unavailable. */
    fun predictPoint(ev: MotionEvent): PointF? {
        val algo = algorithmManager ?: return null
        return runCatching {
            if (algo.isEstimateEnable) algo.computeEstimatePoint(ev) else null
        }.getOrNull()
    }

    /**
     * Drives vivo Pencil 2/3 writing haptic vibration from the activity touch stream.
     * Turns vibration on at stylus ACTION_DOWN and always off at ACTION_UP / ACTION_CANCEL.
     */
    fun onTouchEvent(ev: MotionEvent, enabled: Boolean) {
        val mgr = stylusManager ?: return
        if (ev.pointerCount == 0) return
        val isStylus = ev.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        if (!isStylus) return
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (enabled && !writingVibrateActive) {
                    writingVibrateActive = true
                    runCatching { mgr.enableWritingVibrate(true) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (writingVibrateActive) {
                    writingVibrateActive = false
                    runCatching { mgr.enableWritingVibrate(false) }
                }
            }
        }
    }

    fun detach() {
        if (!attached) return
        attached = false
        if (writingVibrateActive) {
            writingVibrateActive = false
            runCatching { stylusManager?.enableWritingVibrate(false) }
        }
        runCatching { stylusManager?.destroy() }
        stylusManager = null
        runCatching { algorithmManager?.release() }
        algorithmManager = null
        runCatching {
            val mgr = VivoStylusGestureManagerImpl.getInstance(appContext)
            mgr.unregisterGestureCallback(gestureCallback)
            mgr.unregisterLifecycle(activity)
        }
        runCatching { penService?.unregisterPenStateListener(rawPenStateListener) }
        runCatching { penService?.unregisterPenBatteryListener(batteryListener) }
        runCatching { penService?.unregisterConnectListener(connectListener) }
        penService = null
        if (rawBound) {
            rawBound = false
            runCatching { appContext.unbindService(rawConnection) }
        }
    }
}
