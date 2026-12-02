package kamakaze

import net.minecraftforge.client.ClientCommandHandler
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent
import java.io.File

@Mod(modid = "kamakaze", name = "Kamakaze", version = "1.0.0", clientSideOnly = true)
class Kamakaze {

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        HeldItemConfig.load(File(event.modConfigurationDirectory, "kamakaze.properties"))
        ClientCommandHandler.instance.registerCommand(KamakazeCommand())
        DirectPing.register() // NEW: turns on the ping display
    }
}
