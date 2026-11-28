package kamakaze

import net.minecraft.client.Minecraft
import net.minecraft.command.CommandBase
import net.minecraft.command.CommandException
import net.minecraft.command.ICommandSender
import net.minecraft.util.ChatComponentText

/** /kamakaze  - change held item settings in-game. */
class KamakazeCommand : CommandBase() {

    override fun getCommandName(): String = "kamakaze"

    override fun getCommandUsage(sender: ICommandSender): String = "/kamakaze help"

    override fun canCommandSenderUseCommand(sender: ICommandSender): Boolean = true

    private fun msg(text: String) {
        Minecraft.getMinecraft().thePlayer?.addChatMessage(ChatComponentText("§6[Kamakaze] §f$text"))
    }

    private fun help() {
        msg("Commands:")
        msg("/kamakaze on | off | reset | list")
        msg("/kamakaze size|x|y|z <-1.5 to 1.5>")
        msg("/kamakaze yaw|pitch|roll <-180 to 180>")
        msg("/kamakaze speed <-2 to 1>")
        msg("/kamakaze scaleswing|ignorehaste <true/false>")
        msg("/kamakaze drinking <0, 1 or 2>")
    }

    private fun list() {
        val c = HeldItemConfig
        msg("enabled=${c.enabled} size=${c.size} x=${c.x} y=${c.y} z=${c.z}")
        msg("yaw=${c.yaw} pitch=${c.pitch} roll=${c.roll} speed=${c.speed}")
        msg("scaleswing=${c.scaleSwing} ignorehaste=${c.ignoreHaste} drinking=${c.drinkingFix}")
    }

    @Throws(CommandException::class)
    override fun processCommand(sender: ICommandSender, args: Array<String>) {
        val c = HeldItemConfig
        if (args.isEmpty() || args[0].equals("help", true)) {
            help()
            return
        }
        val key = args[0].lowercase()
        when (key) {
            "on" -> { c.enabled = true; msg("Turned on.") }
            "off" -> { c.enabled = false; msg("Turned off.") }
            "reset" -> { c.reset(); msg("Reset to vanilla look.") }
            "list" -> list()
            else -> {
                val raw = args.getOrNull(1)
                if (raw == null) {
                    msg("Missing a value. Try /kamakaze help")
                    return
                }
                val num = raw.toFloatOrNull()
                val bool = when (raw.lowercase()) {
                    "true", "on", "yes" -> true
                    "false", "off", "no" -> false
                    else -> null
                }
                when (key) {
                    "size" -> if (num != null) c.size = num.coerceIn(-1.5f, 1.5f) else return bad()
                    "x" -> if (num != null) c.x = num.coerceIn(-1.5f, 1.5f) else return bad()
                    "y" -> if (num != null) c.y = num.coerceIn(-1.5f, 1.5f) else return bad()
                    "z" -> if (num != null) c.z = num.coerceIn(-1.5f, 1.5f) else return bad()
                    "yaw" -> if (num != null) c.yaw = num.coerceIn(-180f, 180f) else return bad()
                    "pitch" -> if (num != null) c.pitch = num.coerceIn(-180f, 180f) else return bad()
                    "roll" -> if (num != null) c.roll = num.coerceIn(-180f, 180f) else return bad()
                    "speed" -> if (num != null) c.speed = num.coerceIn(-2f, 1f) else return bad()
                    "drinking" -> if (num != null) c.drinkingFix = num.toInt().coerceIn(0, 2) else return bad()
                    "scaleswing" -> if (bool != null) c.scaleSwing = bool else return bad()
                    "ignorehaste" -> if (bool != null) c.ignoreHaste = bool else return bad()
                    else -> {
                        msg("Unknown setting '$key'. Try /kamakaze help")
                        return
                    }
                }
                msg("Set $key to $raw. (Remember /kamakaze on)")
            }
        }
        c.save()
    }

    private fun bad() {
        msg("That value doesn't work for this setting. Try /kamakaze help")
    }
}
