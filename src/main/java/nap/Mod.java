package nap;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

public class Mod implements ModInitializer {
    private final List<BooleanSupplier> tareas = new ArrayList<>();
    private final List<BooleanSupplier> nuevas = new ArrayList<>();
    private final Set<UUID> ocupados = new HashSet<>();

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            tareas.addAll(nuevas);
            nuevas.clear();
            tareas.removeIf(BooleanSupplier::getAsBoolean);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            tareas.clear(); nuevas.clear(); ocupados.clear();
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            ItemStack s = p.getMainHandItem();
            Cosa c = Cosa.de(s);
            if (c == null) return InteractionResult.PASS;
            if (c.dano > 0) armaDeFuego(p, s, c);
            else if (c == Cosa.VENDA || c == Cosa.BOTIQUIN) curar(p, s, c);
            else if (c == Cosa.GRANADA && !p.getCooldowns().isOnCooldown(s)) {
                p.getCooldowns().addCooldown(s, 60);
                proyectil(p, p.getEyePosition(), p.getLookAngle().scale(1.1), 1.8f);
                s.shrink(1);
            } else return InteractionResult.PASS;
            return InteractionResult.SUCCESS;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            ItemStack s = p.getMainHandItem();
            Cosa c = Cosa.de(s);
            if (c != Cosa.CANON && c != Cosa.GATLING) return InteractionResult.PASS;
            BlockPos b = hit.getBlockPos().relative(hit.getDirection());
            Maquinas.colocar((ServerLevel) world, c, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, p.getYRot());
            s.shrink(1);
            return InteractionResult.SUCCESS;
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            return Maquinas.usar(this, p, (ServerLevel) world, entity);
        });

        CommandRegistrationCallback.EVENT.register((d, registro, entorno) -> d.register(
            Commands.literal("nap").then(Commands.argument("cosa", StringArgumentType.word()).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                String n = StringArgumentType.getString(ctx, "cosa").toUpperCase(Locale.ROOT);
                for (Cosa c : Cosa.values()) if (c.name().equals(n)) {
                    int cantidad = c == Cosa.CARTUCHO || c == Cosa.BALA ? 32 : c == Cosa.VENDA || c == Cosa.GRANADA ? 8 : 1;
                    p.getInventory().add(c.crear(cantidad));
                    return 1;
                }
                if (uniforme(p, n)) return 1;
                p.displayClientMessage(Component.literal("Nombre no válido"), false);
                return 0;
            }))));
    }

    private boolean uniforme(ServerPlayer p, String bando) {
        int color = switch (bando) {
            case "FRANCIA" -> 0x1F2F6B; case "BRITANIA" -> 0xB02020; case "PRUSIA" -> 0x17233D;
            case "RUSIA" -> 0x2E5A32; case "AUSTRIA" -> 0xE8E4D8; case "ESPANA" -> 0xF2F0E6;
            default -> -1;
        };
        if (color < 0) return false;
        ItemStack[] ropa = {new ItemStack(Items.LEATHER_HELMET), new ItemStack(Items.LEATHER_CHESTPLATE),
                new ItemStack(Items.LEATHER_LEGGINGS), new ItemStack(Items.LEATHER_BOOTS)};
        int[] colores = {0x151515, color, 0xEDE8DA, 0x151515};
        String[] nombres = {"Chacó", "Casaca", "Pantalón", "Botas"};
        for (int i = 0; i < 4; i++) {
            ropa[i].set(DataComponents.DYED_COLOR, new DyedItemColor(colores[i]));
            ropa[i].set(DataComponents.CUSTOM_NAME, Component.literal(nombres[i] + " de " + bando));
            p.getInventory().add(ropa[i]);
        }
        return true;
    }

    void tarea(int espera, BooleanSupplier accion) {
        int[] t = {espera};
        nuevas.add(() -> t[0]-- <= 0 && accion.getAsBoolean());
    }

    static void aviso(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }

    static void estruendo(ServerLevel w, Vec3 v, float volumen, float tono) {
        w.playSound(null, v.x, v.y, v.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, volumen, tono);
        w.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, v.x, v.y, v.z, 5, 0.1, 0.1, 0.1, 0.01);
    }

    private void curar(ServerPlayer p, ItemStack s, Cosa c) {
        if (p.getCooldowns().isOnCooldown(s) || p.getHealth() >= p.getMaxHealth()) return;
        boolean botiquin = c == Cosa.BOTIQUIN;
        p.getCooldowns().addCooldown(s, botiquin ? 600 : 100);
        p.heal(botiquin ? 12 : 4);
        if (botiquin) p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
        s.shrink(1);
    }

    private ItemStack cartucho(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (Cosa.de(s) == Cosa.CARTUCHO) return s;
        }
        return null;
    }

    private void armaDeFuego(ServerPlayer p, ItemStack s, Cosa c) {
        if (ocupados.contains(p.getUUID())) return;
        ServerLevel w = (ServerLevel) p.level();
        if (s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBooleanOr("cargada", false)) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putBoolean("cargada", false));
            estruendo(w, p.getEyePosition().add(p.getLookAngle()), 1.5f, 1.8f);
            Map<LivingEntity, Float> heridos = new HashMap<>();
            for (int n = c == Cosa.TRABUCO ? 6 : 1; n > 0; n--) {
                LivingEntity v = rayo(w, p, p.getEyePosition(), c.dispersion);
                if (v != null) heridos.merge(v, c.dano, Float::sum);
            }
            heridos.forEach((v, dano) -> v.hurtServer(w, w.damageSources().playerAttack(p), dano));
        } else if (cartucho(p) == null) {
            aviso(p, "Sin cartuchos");
        } else {
            ocupados.add(p.getUUID());
            aviso(p, "Recargando...");
            tarea(c.recarga, () -> {
                ocupados.remove(p.getUUID());
                ItemStack municion = cartucho(p);
                if (p.getMainHandItem() == s && municion != null) {
                    municion.shrink(1);
                    CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putBoolean("cargada", true));
                    aviso(p, "¡Cargada!");
                }
                return true;
            });
        }
    }

    LivingEntity rayo(ServerLevel w, ServerPlayer p, Vec3 origen, double dispersion) {
        Random r = new Random();
        Vec3 dir = p.getLookAngle().add(new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian())
                .scale(dispersion / 2)).normalize();
        Vec3 fin = w.clip(new ClipContext(origen, origen.add(dir.scale(60)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
        EntityHitResult h = ProjectileUtil.getEntityHitResult(p, origen, fin, new AABB(origen, fin).inflate(1),
                e -> e instanceof LivingEntity && !(e instanceof ArmorStand) && e.isAlive(),
                origen.distanceToSqr(fin));
        return h != null && h.getEntity() instanceof LivingEntity v ? v : null;
    }

    // Balas de cañón y granadas: se simulan sin crear entidades
    void proyectil(ServerPlayer p, Vec3 inicio, Vec3 velocidad, float potencia) {
        ServerLevel w = (ServerLevel) p.level();
        Vec3[] pos = {inicio}, vel = {velocidad};
        int[] vida = {100};
        tarea(0, () -> {
            Vec3 sig = pos[0].add(vel[0]);
            BlockHitResult bloque = w.clip(new ClipContext(pos[0], sig,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            Vec3 fin = bloque.getLocation();
            EntityHitResult h = ProjectileUtil.getEntityHitResult(p, pos[0], fin,
                    new AABB(pos[0], fin).inflate(1),
                    e -> e instanceof LivingEntity && e.isAlive(), pos[0].distanceToSqr(fin));
            boolean choca = h != null || bloque.getType() != HitResult.Type.MISS || --vida[0] <= 0;
            if (choca) {
                Vec3 x = h != null ? h.getLocation() : fin;
                w.explode(p, x.x, x.y, x.z, potencia, Level.ExplosionInteraction.NONE);
                return true;
            }
            w.sendParticles(ParticleTypes.LARGE_SMOKE, sig.x, sig.y, sig.z, 3, 0.05, 0.05, 0.05, 0);
            pos[0] = sig;
            vel[0] = vel[0].add(0, -0.04, 0);
            return false;
        });
    }
}
