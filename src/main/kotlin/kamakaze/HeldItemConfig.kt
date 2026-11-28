package kamakaze

import java.io.File
import java.util.Properties

/**
 * Settings holder. Saved to config/kamakaze.properties.
 * Defaults = vanilla look.
 */
object HeldItemConfig {
    var enabled = false          // global toggle
    var size = 0f                // -1.5 .. 1.5  (scale = 0.4 * e^size)
    var scaleSwing = true        // also scale the swing animation
    var x = 0f                   // -1.5 .. 1.5
    var y = 0f
    var z = 0f
    var yaw = 0f                 // -180 .. 180
    var pitch = 0f
    var roll = 0f
    var speed = 0f               // -2 .. 1  (swing length = 6 * e^-speed)
    var ignoreHaste = true       // speed overrides haste/mining fatigue
    var drinkingFix = 2          // 0 = no fix, 1 = rotationless, 2 = fixed

    private var file: File? = null

    fun reset() {
        size = 0f; x = 0f; y = 0f; z = 0f
        yaw = 0f; pitch = 0f; roll = 0f
        scaleSwing = true
        speed = 0f; ignoreHaste = true
    }

    fun load(f: File) {
        file = f
        if (!f.exists()) return
        try {
            val p = Properties()
            f.inputStream().use { p.load(it) }
            enabled = p.getProperty("enabled", "false").toBoolean()
            size = p.getProperty("size", "0").toFloatOrNull() ?: 0f
            scaleSwing = p.getProperty("scaleSwing", "true").toBoolean()
            x = p.getProperty("x", "0").toFloatOrNull() ?: 0f
            y = p.getProperty("y", "0").toFloatOrNull() ?: 0f
            z = p.getProperty("z", "0").toFloatOrNull() ?: 0f
            yaw = p.getProperty("yaw", "0").toFloatOrNull() ?: 0f
            pitch = p.getProperty("pitch", "0").toFloatOrNull() ?: 0f
            roll = p.getProperty("roll", "0").toFloatOrNull() ?: 0f
            speed = p.getProperty("speed", "0").toFloatOrNull() ?: 0f
            ignoreHaste = p.getProperty("ignoreHaste", "true").toBoolean()
            drinkingFix = p.getProperty("drinkingFix", "2").toIntOrNull() ?: 2
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun save() {
        val f = file ?: return
        try {
            val p = Properties()
            p.setProperty("enabled", enabled.toString())
            p.setProperty("size", size.toString())
            p.setProperty("scaleSwing", scaleSwing.toString())
            p.setProperty("x", x.toString())
            p.setProperty("y", y.toString())
            p.setProperty("z", z.toString())
            p.setProperty("yaw", yaw.toString())
            p.setProperty("pitch", pitch.toString())
            p.setProperty("roll", roll.toString())
            p.setProperty("speed", speed.toString())
            p.setProperty("ignoreHaste", ignoreHaste.toString())
            p.setProperty("drinkingFix", drinkingFix.toString())
            f.parentFile?.mkdirs()
            f.outputStream().use { p.store(it, "Kamakaze held item settings") }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
