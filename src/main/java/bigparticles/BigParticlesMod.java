package bigparticles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

@Mod(modid = "bigparticles", name = "Big Step Particles", version = "1.0", clientSideOnly = true)
public class BigParticlesMod {

    // Tamanho atual (mude pelo /steps). 1.0 = normal.
    public static float scale = 3.0F;
    public static boolean enabled = false;
    public static boolean openGui = false;

    public static final Set<EntityFX> seen = Collections.newSetFromMap(new WeakHashMap<EntityFX, Boolean>());

    private static KeyBinding toggleKey;
    private static Field layersField;

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        toggleKey = new KeyBinding("Particulas grandes (ligar/desligar)", Keyboard.KEY_K, "Big Step Particles");
        ClientRegistry.registerKeyBinding(toggleKey);
        ClientCommandHandler.instance.registerCommand(new CommandSteps());
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();

        // abre a tela no tick seguinte (se abrir direto no comando, o chat a fecha)
        if (openGui) {
            openGui = false;
            mc.displayGuiScreen(new GuiSteps());
        }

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

                        if (nearSprintingPlayer(mc, fx)) {
                            fx.multipleParticleScaleBy(scale);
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

class CommandSteps extends CommandBase {
    @Override public String getCommandName() { return "steps"; }
    @Override public String getCommandUsage(ICommandSender s) { return "/steps"; }
    @Override public int getRequiredPermissionLevel() { return 0; }
    @Override public boolean canCommandSenderUseCommand(ICommandSender s) { return true; }

    @Override
    public void processCommand(ICommandSender s, String[] args) {
        BigParticlesMod.openGui = true;
    }
}

class GuiSteps extends GuiScreen {
    private GuiButton toggleBtn;

    private String toggleText() {
        return "Particulas: " + (BigParticlesMod.enabled ? "GRANDES (ligado)" : "NORMAIS (desligado)");
    }

    @Override
    public void initGui() {
        buttonList.clear();
        buttonList.add(new ScaleSlider(1, width / 2 - 100, height / 2 - 30, 200, 20));
        toggleBtn = new GuiButton(2, width / 2 - 100, height / 2, 200, 20, toggleText());
        buttonList.add(toggleBtn);
        buttonList.add(new GuiButton(3, width / 2 - 100, height / 2 + 30, 200, 20, "Concluir"));
    }

    @Override
    protected void actionPerformed(GuiButton b) throws IOException {
        if (b.id == 2) {
            BigParticlesMod.enabled = !BigParticlesMod.enabled;
            BigParticlesMod.seen.clear();
            toggleBtn.displayString = toggleText();
        } else if (b.id == 3) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, "Particulas de corrida", width / 2, height / 2 - 60, 0xFFFFFF);
        super.drawScreen(mx, my, pt);
    }
}

class ScaleSlider extends GuiButton {
    private static final float MIN = 1.0F, MAX = 8.0F;
    private float value;
    private boolean dragging;

    ScaleSlider(int id, int x, int y, int w, int h) {
        super(id, x, y, w, h, "");
        value = (BigParticlesMod.scale - MIN) / (MAX - MIN);
        updateText();
    }

    private void apply() {
        BigParticlesMod.scale = Math.round((MIN + value * (MAX - MIN)) * 10F) / 10F;
        updateText();
    }

    private void updateText() {
        displayString = "Tamanho: " + BigParticlesMod.scale + "x";
    }

    private void setFromMouse(int mx) {
        value = (mx - (xPosition + 4)) / (float) (width - 8);
        value = Math.max(0F, Math.min(1F, value));
        apply();
    }

    @Override
    protected int getHoverState(boolean mouseOver) {
        return 0;
    }

    @Override
    protected void mouseDragged(Minecraft mc, int mx, int my) {
        if (!visible) return;
        if (dragging) setFromMouse(mx);
        mc.getTextureManager().bindTexture(buttonTextures);
        GlStateManager.color(1F, 1F, 1F, 1F);
        int pos = xPosition + (int) (value * (width - 8));
        drawTexturedModalRect(pos, yPosition, 0, 66, 4, 20);
        drawTexturedModalRect(pos + 4, yPosition, 196, 66, 4, 20);
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mx, int my) {
        if (super.mousePressed(mc, mx, my)) {
            dragging = true;
            setFromMouse(mx);
            return true;
        }
        return false;
    }

    @Override
    public void mouseReleased(int mx, int my) {
        dragging = false;
    }
}
