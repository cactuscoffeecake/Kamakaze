package kamakaze

import net.minecraft.client.Minecraft
import net.minecraft.command.CommandBase
import net.minecraft.command.ICommandSender
import net.minecraft.network.EnumConnectionState
import net.minecraft.network.NetworkManager
import net.minecraft.network.handshake.client.C00Handshake
import net.minecraft.network.status.INetHandlerStatusClient
import net.minecraft.network.status.client.C00PacketServerQuery
import net.minecraft.network.status.client.C01PacketPing
import net.minecraft.network.status.server.S00PacketServerInfo
import net.minecraft.network.status.server.S01PacketPong
import net.minecraft.client.multiplayer.ServerAddress
import net.minecraft.util.ChatComponentText
import net.minecraft.util.IChatComponent
import net.minecraftforge.client.ClientCommandHandler
import net.minecraftforge.client.event.RenderGameOverlayEvent
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent
import java.io.File
import java.net.InetAddress
import java.util.LinkedList
import java.util.Properties
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Measures real network ping by doing the same "status ping" the server list does,
 * on a separate background connection. It does not use the tab list number.
 *
 * Commands: /dping toggle | tab | pos <x> <y> | interval <seconds>
 */
object DirectPing {
    private val mc: Minecraft get() = Minecraft.getMinecraft()
    private val tracker = PingTracker()

    private var enabled = true
    private var showTab = true
    private var x = 5
    private var y = 5
    private var intervalSec = 5

    private var ticks = Int.MAX_VALUE // MAX_VALUE = "ping as soon as possible"
    private var lastServer: String? = null
    private var file: File? = null

    /** Call this once from Kamakaze.preInit. */
    fun register() {
        file = File(mc.mcDataDir, "config/kamakaze-ping.properties")
        load()
        MinecraftForge.EVENT_BUS.register(this)
        ClientCommandHandler.instance.registerCommand(PingCommand())
    }

    // ---------------------------------------------------------------- settings

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        try {
            val p = Properties()
            f.inputStream().use { p.load(it) }
            enabled = p.getProperty("enabled", "true").toBoolean()
            showTab = p.getProperty("showTab", "true").toBoolean()
            x = p.getProperty("x", "5").toIntOrNull() ?: 5
            y = p.getProperty("y", "5").toIntOrNull() ?: 5
            intervalSec = (p.getProperty("intervalSeconds", "5").toIntOrNull() ?: 5).coerceIn(2, 60)
        } catch (ex: Exception) {
            // bad file: keep defaults
        }
    }

    private fun save() {
        val f = file ?: return
        try {
            f.parentFile?.mkdirs()
            val p = Properties()
            p.setProperty("enabled", enabled.toString())
            p.setProperty("showTab", showTab.toString())
            p.setProperty("x", x.toString())
            p.setProperty("y", y.toString())
            p.setProperty("intervalSeconds", intervalSec.toString())
            f.outputStream().use { p.store(it, "Kamakaze direct ping settings") }
        } catch (ex: Exception) {
            // ignore, settings just won't persist
        }
    }

    // ------------------------------------------------------------------ events

    @SubscribeEvent
    fun onTick(e: TickEvent.ClientTickEvent) {
        if (e.phase != TickEvent.Phase.END) return

        val sd = mc.currentServerData
        if (mc.theWorld == null || sd == null) { // singleplayer or not connected
            tracker.reset()
            lastServer = null
            ticks = Int.MAX_VALUE
            return
        }
        if (sd.serverIP != lastServer) { // joined a different server
            tracker.reset()
            lastServer = sd.serverIP
            ticks = Int.MAX_VALUE
        }
        if (!enabled) return

        if (ticks >= intervalSec * 20) {
            ticks = 0
            tracker.request(sd.serverIP)
        } else {
            ticks++
        }
    }

    @SubscribeEvent
    fun onRender(e: RenderGameOverlayEvent.Post) {
        if (e.type != RenderGameOverlayEvent.ElementType.TEXT || !enabled) return
        if (mc.gameSettings.showDebugInfo || mc.currentServerData == null) return

        val ping = tracker.last
        var text = if (ping < 0) "Ping: ..." else "Ping: $ping ms (avg ${tracker.average()})"
        val color = when {
            ping < 0 -> 0xAAAAAA
            ping < 80 -> 0x55FF55
            ping < 150 -> 0xFFFF55
            else -> 0xFF5555
        }

        val player = mc.thePlayer
        if (showTab && player != null) {
            val info = mc.netHandler?.getPlayerInfo(player.uniqueID)
            if (info != null) text += "  |  Tab: ${info.responseTime} ms"
        }
        mc.fontRendererObj.drawStringWithShadow(text, x.toFloat(), y.toFloat(), color)
    }

    // ----------------------------------------------------------------- command

    private class PingCommand : CommandBase() {
        override fun getCommandName() = "dping"

        override fun getCommandUsage(sender: ICommandSender) =
            "/dping toggle | tab | pos <x> <y> | interval <seconds>"

        override fun getRequiredPermissionLevel() = 0

        override fun canCommandSenderUseCommand(sender: ICommandSender) = true

        override fun processCommand(sender: ICommandSender, args: Array<String>) {
            if (args.isEmpty()) { msg(sender, getCommandUsage(sender)); return }
            when (args[0].lowercase()) {
                "toggle" -> {
                    enabled = !enabled
                    msg(sender, "Ping display " + if (enabled) "on" else "off")
                }
                "tab" -> {
                    showTab = !showTab
                    msg(sender, "Tab ping " + if (showTab) "shown" else "hidden")
                }
                "pos" -> {
                    val nx = args.getOrNull(1)?.toIntOrNull()
                    val ny = args.getOrNull(2)?.toIntOrNull()
                    if (nx == null || ny == null) { msg(sender, "Usage: /dping pos <x> <y>"); return }
                    x = nx
                    y = ny
                    msg(sender, "Position set to $x, $y")
                }
                "interval" -> {
                    val n = args.getOrNull(1)?.toIntOrNull()
                    if (n == null) { msg(sender, "Usage: /dping interval <seconds>"); return }
                    intervalSec = n.coerceIn(2, 60)
                    msg(sender, "Pinging every ${intervalSec}s")
                }
                else -> { msg(sender, getCommandUsage(sender)); return }
            }
            save()
        }

        private fun msg(sender: ICommandSender, text: String) {
            sender.addChatMessage(ChatComponentText("[DirectPing] $text"))
        }
    }

    // ----------------------------------------------------------------- pinging

    /** Does the status ping on a background thread so the game never freezes. */
    private class PingTracker {
        private val timeoutMs = 5000L
        private val pool = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "DirectPing-Worker").apply { isDaemon = true }
        }
        private val samples = LinkedList<Long>()

        @Volatile var last = -1L
        @Volatile private var busy = false
        @Volatile private var busySince = 0L
        @Volatile private var generation = 0 // bumps on reset so old results get ignored

        fun average(): Long = synchronized(samples) {
            if (samples.isEmpty()) -1L else Math.round(samples.sum().toDouble() / samples.size)
        }

        fun reset() {
            generation++
            last = -1L
            synchronized(samples) { samples.clear() }
        }

        @Synchronized
        fun request(serverIp: String) {
            val now = System.currentTimeMillis()
            if (busy && now - busySince < timeoutMs + 1000) return // previous ping still running
            busy = true
            busySince = now
            val gen = generation
            pool.execute { ping(serverIp, gen) }
        }

        private fun record(ms: Long, gen: Int) {
            if (gen != generation) return
            last = ms
            synchronized(samples) {
                samples.add(ms)
                while (samples.size > 5) samples.removeFirst()
            }
        }

        private fun ping(serverIp: String, gen: Int) {
            try {
                val addr = ServerAddress.fromString(serverIp)
                val manager = NetworkManager.createNetworkManagerAndConnect(
                    InetAddress.getByName(addr.getIP()), addr.getPort(), false
                )

                var sentAt = 0L

                manager.setNetHandler(object : INetHandlerStatusClient {
                    override fun handleServerInfo(packetIn: S00PacketServerInfo) {
                        // Start the stopwatch only now, so connecting/handshaking is not counted.
                        sentAt = System.nanoTime()
                        manager.sendPacket(C01PacketPing(sentAt))
                    }

                    override fun handlePong(packetIn: S01PacketPong) {
                        val ms = Math.round((System.nanoTime() - sentAt) / 1_000_000.0)
                        record(ms, gen)
                        manager.closeChannel(ChatComponentText("done"))
                        busy = false
                    }

                    override fun onDisconnect(reason: IChatComponent) {
                        busy = false
                    }
                })

                manager.sendPacket(C00Handshake(47, addr.getIP(), addr.getPort(), EnumConnectionState.STATUS))
                manager.sendPacket(C00PacketServerQuery())

                // Safety net: close the connection if the server never answers.
                pool.schedule({ manager.closeChannel(ChatComponentText("timeout")) }, timeoutMs, TimeUnit.MILLISECONDS)
            } catch (ex: Exception) {
                busy = false
            }
        }
    }
}
