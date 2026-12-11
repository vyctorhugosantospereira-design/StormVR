package com.stormvr.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.stormvr.app.core.ImuFusion

/**
 * JOY-CON / PRO CONTROLLER como controle de movimento (3DoF): lê o GIROSCÓPIO e o ACELERÔMETRO do controle que o Android
 * libera (InputDevice.getSensorManager, Android 12+), calcula a orientação (core/ImuFusion) e entrega igual a um ESP32:
 *  - na Sala VR (laser que aponta com o controle) pelo ControllerHub;
 *  - no SteamVR pelo BtForward (KbtPacketQ), se "Enviar controles ao PC" estiver ligado.
 * Joy-Con (L) = mão esquerda, Joy-Con (R) e Pro Controller = mão direita.
 * Botões: ZL/ZR = gatilho, L/R = grip, A/B/X/Y, +/- = menu, clique do analógico. O analógico vira o joystick.
 * Se o Android do aparelho não liberar os sensores do controle, [status] diz isso (os botões continuam como gamepad).
 */
object JoyConMotion {
    private class Pad(val id: Int, val name: String, val left: Boolean, val sm: SensorManager, val gyro: Sensor, val acc: Sensor) {
        val fusion = ImuFusion()
        @Volatile var buttons = 0
        @Volatile var jx = 0f
        @Volatile var jy = 0f
        val accel = FloatArray(3)
        var haveAcc = false
        var events = 0L
        lateinit var listener: SensorEventListener
    }

    private val pads = HashMap<Int, Pad>()
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var im: InputManager? = null
    @Volatile var status = "Joy-Con: nenhum conectado"
        private set
    /** Joy-Con sem sensores liberados pelo Android (só botões). */
    @Volatile var withoutSensors = 0
        private set

    fun isNintendo(d: InputDevice?): Boolean =
        d != null && (d.vendorId == 0x057e || d.name.contains("Joy-Con", true) || d.name.contains("Pro Controller", true))

    /** true se este evento é de um Joy-Con com movimento ligado (a Sala VR então não usa como gamepad comum). */
    fun owns(deviceId: Int): Boolean = synchronized(pads) { pads.containsKey(deviceId) }
    fun active(): Boolean = synchronized(pads) { pads.isNotEmpty() }

    @Synchronized
    fun start(ctx: Context) {
        if (thread != null) { scan(); return }
        val th = HandlerThread("StormVR-JoyCon").also { it.start() }
        thread = th
        handler = Handler(th.looper)
        val m = ctx.getSystemService(Context.INPUT_SERVICE) as InputManager
        im = m
        m.registerInputDeviceListener(devListener, handler)
        scan()
    }

    @Synchronized
    fun stop() {
        im?.unregisterInputDeviceListener(devListener)
        im = null
        synchronized(pads) {
            for (p in pads.values) {
                try { p.sm.unregisterListener(p.listener) } catch (_: Exception) {}
                ControllerHub.release("joycon:${p.id}")
            }
            pads.clear()
        }
        thread?.quitSafely(); thread = null; handler = null
        status = "Joy-Con: parado"
    }

    private val devListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) { scan() }
        override fun onInputDeviceRemoved(deviceId: Int) { remove(deviceId); updateStatus() }
        override fun onInputDeviceChanged(deviceId: Int) { remove(deviceId); scan() }
    }

    private fun remove(id: Int) {
        synchronized(pads) {
            val p = pads.remove(id) ?: return
            try { p.sm.unregisterListener(p.listener) } catch (_: Exception) {}
            ControllerHub.release("joycon:$id")
        }
    }

    private fun scan() {
        var noSensors = 0
        for (id in InputDevice.getDeviceIds()) {
            val d = InputDevice.getDevice(id) ?: continue
            if (!isNintendo(d)) continue
            if (synchronized(pads) { pads.containsKey(id) }) continue
            if (Build.VERSION.SDK_INT < 31) { noSensors++; continue }
            val sm = try { d.sensorManager } catch (_: Exception) { null }
            val gyro = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
            val acc = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (sm == null || gyro == null || acc == null) { noSensors++; continue }
            val left = d.name.contains("(L)") || d.name.contains("Left", true)
            val p = Pad(id, d.name, left, sm, gyro, acc)
            p.listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) = onSensor(p, e)
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            sm.registerListener(p.listener, acc, SensorManager.SENSOR_DELAY_FASTEST, handler)
            sm.registerListener(p.listener, gyro, SensorManager.SENSOR_DELAY_FASTEST, handler)
            synchronized(pads) { pads[id] = p }
        }
        withoutSensors = noSensors
        updateStatus()
    }

    private fun updateStatus() {
        val names = synchronized(pads) { pads.values.map { (if (it.left) "esquerda: " else "direita: ") + it.name } }
        status = when {
            names.isNotEmpty() -> "Joy-Con com movimento: " + names.joinToString(" | ")
            withoutSensors > 0 -> "Joy-Con conectado, mas o Android deste celular não liberou o giroscópio dele (só botões)"
            else -> "Joy-Con: nenhum conectado (pareie no Bluetooth do celular)"
        }
    }

    private fun onSensor(p: Pad, e: SensorEvent) {
        if (e.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            p.accel[0] = e.values[0]; p.accel[1] = e.values[1]; p.accel[2] = e.values[2]; p.haveAcc = true
            return
        }
        if (!p.haveAcc) return
        p.fusion.update(e.timestamp, e.values[0], e.values[1], e.values[2], p.accel[0], p.accel[1], p.accel[2])
        p.events++
        val q = p.fusion.q
        val eul = p.fusion.euler()
        val hand = ControllerHub.submit("joycon:${p.id}", p.left, p.buttons, p.jx, p.jy, eul[0], eul[1], eul[2], "Joy-Con")
        if (hand != null) BtForward.onBle(hand, p.buttons, p.jx, p.jy, eul[0], eul[1], eul[2], floatArrayOf(q[0], q[1], q[2], q[3]))
    }

    /** Botões do Joy-Con (chamar no dispatchKeyEvent). Devolve true se o evento foi usado. */
    fun onKey(ev: KeyEvent): Boolean {
        val p = synchronized(pads) { pads[ev.deviceId] } ?: return false
        val bit = ImuFusion.buttonBit(ev.keyCode)
        if (bit == 0) return false
        if (ev.action == KeyEvent.ACTION_DOWN) p.buttons = p.buttons or bit
        else if (ev.action == KeyEvent.ACTION_UP) p.buttons = p.buttons and bit.inv()
        return true
    }

    /** Analógico do Joy-Con (chamar no dispatchGenericMotionEvent). */
    fun onMotion(ev: MotionEvent): Boolean {
        val p = synchronized(pads) { pads[ev.deviceId] } ?: return false
        p.jx = ev.getAxisValue(MotionEvent.AXIS_X)
        p.jy = -ev.getAxisValue(MotionEvent.AXIS_Y)
        return true
    }
}
