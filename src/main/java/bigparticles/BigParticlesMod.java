package bigparticles;

import net.minecraft.block.state.IBlockState;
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
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

import java.awt.Color;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

@Mod(modid = "bigparticles", name = "Big Step Particles", version = "1.0", clientSideOnly = true)
public class BigParticlesMod {

    public static boolean openGui = false;
    public static final Set<EntityFX> seen = Collections.newSetFromMap(new WeakHashMap<EntityFX, Boolean>());

    private static KeyBinding toggleKey;
    private static Field layersField;

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        StepsConfig.load();
        toggleKey = new KeyBinding("Particulas grandes (ligar/desligar)", Keyboard.KEY_K, "Big Step Particles");
        ClientRegistry.registerKeyBinding(toggleKey);
        ClientCommandHandler.instance.registerCommand(new CommandSteps());
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();

        if (openGui) {
            openGui = false;
            mc.displayGuiScreen(new GuiSteps());
        }

        while (toggleKey.isPressed()) {
            StepsConfig.enabled = !StepsConfig.enabled;
            seen.clear();
            StepsConfig.save();
            if (mc.thePlayer != null) {
                mc.thePlayer.addChatMessage(new ChatComponentText(
                        "\u00a77[Particulas] " + (StepsConfig.enabled ? "\u00a7aGRANDES" : "\u00a7cNORMAIS")));
            }
        }

        if (!StepsConfig.enabled || mc.thePlayer == null || mc.theWorld == null || mc.effectRenderer == null) return;

        try {
            List<EntityFX> toAdd = new ArrayList<EntityFX>();
            Object[] outer = (Object[]) getLayers(mc.effectRenderer);
            for (Object o : outer) {
                if (!(o instanceof Object[])) continue;
                for (Object l : (Object[]) o) {
                    if (!(l instanceof List)) continue;
                    @SuppressWarnings("unchecked")
                    List<Object> list = (List<Object>) l;
                    for (int i = 0; i < list.size(); i++) {
                        Object p = list.get(i);
                        if (!(p instanceof EntityDiggingFX)) continue;
                        EntityFX fx = (EntityFX) p;
                        if (!seen.add(fx)) continue; // ja processada

                        EntityPlayer pl = sprintingPlayerNear(mc, fx);
                        if (pl == null) continue;

                        float[] col = pickColor();
                        // sem cor e sem neon: so aumenta a particula original
                        if (col == null && !StepsConfig.neon) {
                            fx.multipleParticleScaleBy(StepsConfig.scale);
                            continue;
                        }

                        IBlockState st;
                        if (col != null) {
                            st = Blocks.snow.getDefaultState(); // textura branca = cor pura
                        } else {
                            st = blockUnder(mc, pl);
                            if (st.getBlock().getRenderType() == -1) {
                                fx.multipleParticleScaleBy(StepsConfig.scale);
                                continue;
                            }
                        }

                        ColorFX n = new ColorFX(mc.theWorld, fx.posX, fx.posY, fx.posZ,
                                fx.motionX, fx.motionY, fx.motionZ, st, StepsConfig.neon);
                        if (col != null) n.setRBGColorF(col[0], col[1], col[2]);
                        n.multipleParticleScaleBy(StepsConfig.scale);
                        seen.add(n);
                        list.remove(i);
                        i--;
                        toAdd.add(n);
                    }
                }
            }
            for (EntityFX n : toAdd) mc.effectRenderer.addEffect(n);
        } catch (Exception ex) {
            ex.printStackTrace();
            StepsConfig.enabled = false;
        }
    }

    // devolve a cor escolhida (r,g,b de 0 a 1) ou null se for "Original"
    static float[] pickColor() {
        if (StepsConfig.colorMode == 1) {
            return new float[]{StepsConfig.r / 255F, StepsConfig.g / 255F, StepsConfig.b / 255F};
        }
        if (StepsConfig.colorMode == 2) {
            int c = rainbowRGB();
            return new float[]{((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F};
        }
        return null;
    }

    static int rainbowRGB() {
        float hue = (System.currentTimeMillis() % 2000L) / 2000F;
        return Color.HSBtoRGB(hue, 1F, 1F) & 0xFFFFFF;
    }

    private static IBlockState blockUnder(Minecraft mc, EntityPlayer pl) {
        BlockPos bp = new BlockPos(MathHelper.floor_double(pl.posX),
                MathHelper.floor_double(pl.posY - 0.2D), MathHelper.floor_double(pl.posZ));
        return mc.theWorld.getBlockState(bp);
    }

    private static EntityPlayer sprintingPlayerNear(Minecraft mc, EntityFX fx) {
        for (EntityPlayer pl : mc.theWorld.playerEntities) {
            if (pl.isSprinting()
                    && Math.abs(fx.posX - pl.posX) < 1.0
                    && Math.abs(fx.posZ - pl.posZ) < 1.0
                    && Math.abs(fx.posY - pl.posY) < 0.6) {
                return pl;
            }
        }
        return null;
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

/** Particula propria: aceita cor e pode brilhar no escuro (neon). */
class ColorFX extends EntityDiggingFX {
    private final boolean neon;

    ColorFX(World w, double x, double y, double z, double mx, double my, double mz, IBlockState st, boolean neon) {
        super(w, x, y, z, mx, my, mz, st);
        this.neon = neon;
    }

    @Override
    public int getBrightnessForRender(float partialTicks) {
        if (neon) return 15728880;
        BlockPos bp = new BlockPos(this.posX, this.posY, this.posZ);
        return this.worldObj.isBlockLoaded(bp) ? this.worldObj.getCombinedLight(bp, 0) : 0;
    }
}

/** Configuracoes salvas em .minecraft/config/bigparticles.properties */
class StepsConfig {
    static float scale = 3.0F;
    static boolean enabled = false;
    static boolean neon = false;
    static int colorMode = 0; // 0 = original, 1 = personalizada, 2 = rainbow
    static int r = 255, g = 0, b = 255;

    private static File file() {
        return new File(Minecraft.getMinecraft().mcDataDir, "config/bigparticles.properties");
    }

    static void load() {
        try {
            File f = file();
            if (!f.exists()) return;
            Properties p = new Properties();
            FileInputStream in = new FileInputStream(f);
            p.load(in);
            in.close();
            scale = clampF(Float.parseFloat(p.getProperty("scale", "3.0")), 1F, 8F);
            enabled = Boolean.parseBoolean(p.getProperty("enabled", "false"));
            neon = Boolean.parseBoolean(p.getProperty("neon", "false"));
            colorMode = Math.max(0, Math.min(2, Integer.parseInt(p.getProperty("colorMode", "0"))));
            r = clampI(Integer.parseInt(p.getProperty("r", "255")));
            g = clampI(Integer.parseInt(p.getProperty("g", "0")));
            b = clampI(Integer.parseInt(p.getProperty("b", "255")));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    static void save() {
        try {
            File f = file();
            f.getParentFile().mkdirs();
            Properties p = new Properties();
            p.setProperty("scale", String.valueOf(scale));
            p.setProperty("enabled", String.valueOf(enabled));
            p.setProperty("neon", String.valueOf(neon));
            p.setProperty("colorMode", String.valueOf(colorMode));
            p.setProperty("r", String.valueOf(r));
            p.setProperty("g", String.valueOf(g));
            p.setProperty("b", String.valueOf(b));
            FileOutputStream out = new FileOutputStream(f);
            p.store(out, "Big Step Particles");
            out.close();
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    private static float clampF(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }
    private static int clampI(int v) { return Math.max(0, Math.min(255, v)); }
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
    private static final String[] MODES = {"Original (do bloco)", "Cor personalizada", "Rainbow"};

    private GuiButton enabledBtn, modeBtn, neonBtn;
    private ValueSlider rSlider, gSlider, bSlider;

    private String enabledText() {
        return "Particulas: " + (StepsConfig.enabled ? "GRANDES (ligado)" : "NORMAIS (desligado)");
    }

    private String neonText() {
        return "Neon: " + (StepsConfig.neon ? "LIGADO" : "desligado");
    }

    @Override
    public void initGui() {
        buttonList.clear();
        int lx = width / 2 - 155, rx = width / 2 + 5, w = 150;
        int top = height / 2 - 55;

        buttonList.add(new ValueSlider(1, lx, top, w, 20, "Tamanho", "x", 1F, 8F, false,
                StepsConfig.scale, new Consumer<Float>() {
            public void accept(Float v) { StepsConfig.scale = v; }
        }));
        enabledBtn = new GuiButton(2, lx, top + 24, w, 20, enabledText());
        modeBtn = new GuiButton(3, lx, top + 48, w, 20, "Cor: " + MODES[StepsConfig.colorMode]);
        neonBtn = new GuiButton(4, lx, top + 72, w, 20, neonText());
        buttonList.add(enabledBtn);
        buttonList.add(modeBtn);
        buttonList.add(neonBtn);
        buttonList.add(new GuiButton(5, lx, top + 96, w, 20, "Concluir"));

        rSlider = new ValueSlider(6, rx, top, w, 20, "Vermelho", "", 0F, 255F, true,
                StepsConfig.r, new Consumer<Float>() {
            public void accept(Float v) { StepsConfig.r = Math.round(v); }
        });
        gSlider = new ValueSlider(7, rx, top + 24, w, 20, "Verde", "", 0F, 255F, true,
                StepsConfig.g, new Consumer<Float>() {
            public void accept(Float v) { StepsConfig.g = Math.round(v); }
        });
        bSlider = new ValueSlider(8, rx, top + 48, w, 20, "Azul", "", 0F, 255F, true,
                StepsConfig.b, new Consumer<Float>() {
            public void accept(Float v) { StepsConfig.b = Math.round(v); }
        });
        buttonList.add(rSlider);
        buttonList.add(gSlider);
        buttonList.add(bSlider);
        updateSliders();
    }

    private void updateSliders() {
        boolean on = StepsConfig.colorMode == 1;
        rSlider.enabled = on;
        gSlider.enabled = on;
        bSlider.enabled = on;
    }

    @Override
    protected void actionPerformed(GuiButton btn) throws IOException {
        if (btn.id == 2) {
            StepsConfig.enabled = !StepsConfig.enabled;
            BigParticlesMod.seen.clear();
            enabledBtn.displayString = enabledText();
        } else if (btn.id == 3) {
            StepsConfig.colorMode = (StepsConfig.colorMode + 1) % 3;
            modeBtn.displayString = "Cor: " + MODES[StepsConfig.colorMode];
            updateSliders();
        } else if (btn.id == 4) {
            StepsConfig.neon = !StepsConfig.neon;
            neonBtn.displayString = neonText();
        } else if (btn.id == 5) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        int top = height / 2 - 55;
        drawRect(width / 2 - 165, top - 28, width / 2 + 165, top + 126, 0xAA000000);
        drawCenteredString(fontRendererObj, "Particulas de corrida", width / 2, top - 18, 0xFFFFFF);
        super.drawScreen(mx, my, pt);

        // previa da cor (coluna da direita)
        int px = width / 2 + 5, py = top + 78;
        if (StepsConfig.colorMode == 0) {
            drawString(fontRendererObj, "Cor original do bloco", px, py + 4, 0xAAAAAA);
        } else {
            int rgb = StepsConfig.colorMode == 2
                    ? BigParticlesMod.rainbowRGB()
                    : (StepsConfig.r << 16) | (StepsConfig.g << 8) | StepsConfig.b;
            drawRect(px - 1, py - 1, px + 151, py + 17, 0xFFFFFFFF);
            drawRect(px, py, px + 150, py + 16, 0xFF000000 | rgb);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void onGuiClosed() {
        StepsConfig.save();
    }
}

class ValueSlider extends GuiButton {
    private final String label, suffix;
    private final float min, max;
    private final boolean integer;
    private final Consumer<Float> onChange;
    private float value;
    private boolean dragging;

    ValueSlider(int id, int x, int y, int w, int h, String label, String suffix,
                float min, float max, boolean integer, float initial, Consumer<Float> onChange) {
        super(id, x, y, w, h, "");
        this.label = label;
        this.suffix = suffix;
        this.min = min;
        this.max = max;
        this.integer = integer;
        this.onChange = onChange;
        this.value = (initial - min) / (max - min);
        refresh(false);
    }

    private float current() {
        float v = min + value * (max - min);
        return integer ? Math.round(v) : Math.round(v * 10F) / 10F;
    }

    private void refresh(boolean notify) {
        float v = current();
        displayString = label + ": " + (integer ? String.valueOf((int) v) : String.valueOf(v)) + suffix;
        if (notify) onChange.accept(v);
    }

    private void setFromMouse(int mx) {
        value = (mx - (xPosition + 4)) / (float) (width - 8);
        value = Math.max(0F, Math.min(1F, value));
        refresh(true);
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
