package bigparticles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

@Mod(modid = "bigparticles", name = "Big Step Particles", version = "1.0", clientSideOnly = true)
public class BigParticlesMod {

    // Tamanho das particulas quando ligado. 1.0 = normal, 3.0 = bem grande, 4.0+ = gigante.
    public static final float SCALE = 3.0F;

    private static boolean enabled = false;
    private static KeyBinding toggleKey;
    private static Field layersField;
    private final Set<EntityFX> seen = Collections.newSetFromMap(new WeakHashMap<EntityFX, Boolean>());

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        toggleKey = new KeyBinding("Particulas grandes (ligar/desligar)", Keyboard.KEY_K, "Big Step Particles");
        ClientRegistry.registerKeyBinding(toggleKey);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();

        while (toggleKey.isPressed()) {
            enabled = !enabled;
            seen.clear();
            if (mc.thePlayer != null) {
                mc.thePlayer.addChatMessage(new ChatComponentText(
                        "\u00a77[Particulas] " + (enabled ? "\u00a7aGRANDES" : "\u00a7cNORMAIS")));
            }
        }

        if (!enabled || mc.thePlayer == null || mc.theWorld == null || mc.effectRenderer == null) return;

        try {
            Object[] outer = (Object[]) getLayers(mc.effectRenderer);
            for (Object o : outer) {
                if (!(o instanceof Object[])) continue;
                for (Object l : (Object[]) o) {
                    if (!(l instanceof List)) continue;
                    List<?> list = (List<?>) l;
                    for (int i = 0; i < list.size(); i++) {
                        Object p = list.get(i);
                        if (!(p instanceof EntityDiggingFX)) continue;
                        EntityFX fx = (EntityFX) p;
                        if (!seen.add(fx)) continue; // ja processada

                        // aumenta se nasceu nos pes de qualquer jogador correndo
                        if (nearSprintingPlayer(mc, fx)) {
                            fx.multipleParticleScaleBy(SCALE);
                        }
                    }
                }
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            enabled = false;
        }
    }

    private static boolean nearSprintingPlayer(Minecraft mc, EntityFX fx) {
        for (EntityPlayer pl : mc.theWorld.playerEntities) {
            if (pl.isSprinting()
                    && Math.abs(fx.posX - pl.posX) < 1.0
                    && Math.abs(fx.posZ - pl.posZ) < 1.0
                    && Math.abs(fx.posY - pl.posY) < 0.6) {
                return true;
            }
        }
        return false;
    }

    // Acha o campo da lista de particulas pelo tipo (evita depender do nome ofuscado)
    private static Object getLayers(EffectRenderer er) throws Exception {
        if (layersField == null) {
            for (Field f : EffectRenderer.class.getDeclaredFields()) {
                Class<?> t = f.getType();
                if (t.isArray() && t.getComponentType().isArray()) {
                    f.setAccessible(true);
                    layersField = f;
                    break;
                }
            }
        }
        return layersField.get(er);
    }
}
