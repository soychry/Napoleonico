package nap;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Cañón y Gatling, hechos con bloques en miniatura. Su estado se guarda en etiquetas. */
final class Maquinas {
    private static final Set<Entity> disparando = new HashSet<>();

    private static void comando(ServerLevel w, String c) {
        w.getServer().getCommands().performPrefixedCommand(
                w.getServer().createCommandSourceStack().withLevel(w).withSuppressedOutput(), c);
    }

    private static void pieza(ServerLevel w, double x, double y, double z, float yaw, String tags,
                              String bloque, double tx, double ty, double tz, double sx, double sy, double sz) {
        comando(w, String.format(Locale.ROOT,
            "summon minecraft:block_display %f %f %f {Tags:[%s],Rotation:[%ff,0f],block_state:{Name:\"minecraft:%s\"},"
            + "transformation:{translation:[%ff,%ff,%ff],scale:[%ff,%ff,%ff],"
            + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}",
            x, y, z, tags, yaw, bloque, tx, ty, tz, sx, sy, sz));
    }

    static void colocar(ServerLevel w, Cosa c, double x, double y, double z, float yaw) {
        boolean canon = c == Cosa.CANON;
        String id = "\"nap_" + UUID.randomUUID().toString().substring(0, 8) + "\"";
        String tubo = id + ",\"nap_tubo\"";
        double eje = y + (canon ? 0.7 : 0.9);
        if (canon) {
            pieza(w, x, eje, z, yaw, tubo, "polished_blackstone", -0.22, -0.22, -0.6, 0.44, 0.44, 1.7);
            pieza(w, x, eje, z, yaw, tubo, "gold_block", -0.26, -0.26, 0.95, 0.52, 0.52, 0.15);
            pieza(w, x, y, z, yaw, id, "spruce_planks", -0.3, 0.3, -0.8, 0.6, 0.2, 1.2);
        } else {
            for (double a : new double[]{-0.14, 0.04})
                for (double b : new double[]{-0.14, 0.04})
                    pieza(w, x, eje, z, yaw, tubo, "polished_blackstone", a, b, 0, 0.1, 0.1, 1.1);
            pieza(w, x, eje, z, yaw, tubo, "gold_block", -0.2, -0.2, -0.35, 0.4, 0.4, 0.4);
            pieza(w, x, y, z, yaw, id, "spruce_planks", -0.1, 0, -0.2, 0.2, 0.75, 0.2);
        }
        pieza(w, x, y, z, yaw, id, "stripped_dark_oak_log", -0.55, 0, -0.35, 0.18, 0.7, 0.7);
        pieza(w, x, y, z, yaw, id, "stripped_dark_oak_log", 0.37, 0, -0.35, 0.18, 0.7, 0.7);
        comando(w, String.format(Locale.ROOT,
            "summon minecraft:interaction %f %f %f {width:1.3f,height:1.2f,Tags:[\"%s\",%s]}",
            x, y, z, canon ? "nap_canon" : "nap_gatling", id));
    }

    private static List<Entity> piezas(ServerLevel w, Entity base) {
        String id = base.getTags().stream()
                .filter(t -> t.startsWith("nap_") && !t.startsWith("nap_canon") && !t.startsWith("nap_gatling")
                        && !t.equals("nap_polvora") && !t.equals("nap_bala") && !t.startsWith("nap_m:"))
                .findFirst().orElse("");
        return w.getEntities(base, base.getBoundingBox().inflate(3), e -> e.getTags().contains(id));
    }

    private static int municion(Entity g) {
        for (String t : g.getTags()) if (t.startsWith("nap_m:")) return Integer.parseInt(t.substring(6));
        return 0;
    }

    private static void municion(Entity g, int n) {
        g.removeTag("nap_m:" + municion(g));
        g.addTag("nap_m:" + n);
    }

    private static void apuntar(ServerLevel w, Entity base, ServerPlayer p) {
        float pitch = Math.max(-35, Math.min(10, p.getXRot()));
        for (Entity e : piezas(w, base)) {
            e.setYRot(p.getYRot());
            if (e.getTags().contains("nap_tubo")) e.setXRot(pitch);
        }
    }

    static InteractionResult usar(Mod mod, ServerPlayer p, ServerLevel w, Entity m) {
        boolean canon = m.getTags().contains("nap_canon");
        if (!canon && !m.getTags().contains("nap_gatling")) return InteractionResult.PASS;
        ItemStack mano = p.getMainHandItem();

        if (mano.isEmpty() && p.isShiftKeyDown()) {
            piezas(w, m).forEach(Entity::discard);
            p.getInventory().add((canon ? Cosa.CANON : Cosa.GATLING).crear(1));
            if (m.getTags().contains("nap_polvora")) p.getInventory().add(new ItemStack(Items.GUNPOWDER));
            if (m.getTags().contains("nap_bala")) p.getInventory().add(Cosa.BALA.crear(1));
            if (municion(m) > 0) p.getInventory().add(Cosa.CARTUCHO.crear(municion(m)));
            m.discard();
        } else if (canon) {
            if (mano.is(Items.GUNPOWDER) && m.addTag("nap_polvora")) {
                mano.shrink(1);
                Mod.aviso(p, "Pólvora cargada");
            } else if (Cosa.de(mano) == Cosa.BALA && m.addTag("nap_bala")) {
                mano.shrink(1);
                Mod.aviso(p, "Bala cargada");
            } else if (mano.is(Items.FLINT_AND_STEEL)) {
                if (!m.getTags().contains("nap_polvora") || !m.getTags().contains("nap_bala")) {
                    Mod.aviso(p, "Falta pólvora o bala");
                } else {
                    m.removeTag("nap_polvora");
                    m.removeTag("nap_bala");
                    for (Entity e : piezas(w, m)) if (e.getTags().contains("nap_tubo")) {
                        Vec3 dir = Vec3.directionFromRotation(e.getXRot(), e.getYRot());
                        Vec3 boca = e.position().add(dir.scale(1.5));
                        Mod.estruendo(w, boca, 4, 0.6f);
                        mod.proyectil(p, boca, dir.scale(2.5), 2.5f);
                        break;
                    }
                }
            } else if (mano.isEmpty()) {
                apuntar(w, m, p);
                Mod.aviso(p, "Apuntado");
            }
        } else if (Cosa.de(mano) == Cosa.CARTUCHO) {
            int n = Math.min(mano.getCount(), 100 - municion(m));
            mano.shrink(n);
            municion(m, municion(m) + n);
            Mod.aviso(p, "Munición: " + municion(m) + "/100");
        } else if (mano.isEmpty() && municion(m) > 0 && disparando.add(m)) {
            int[] tiros = {20};
            mod.tarea(0, () -> {
                // 10 disparos, uno cada 2 ticks
                if (tiros[0]-- <= 0 || m.isRemoved() || municion(m) == 0 || p.distanceTo(m) > 3) {
                    disparando.remove(m);
                    return true;
                }
                if (tiros[0] % 2 == 0) return false;
                municion(m, municion(m) - 1);
                apuntar(w, m, p);
                Vec3 boca = m.position().add(0, 0.9, 0).add(p.getLookAngle().scale(1.2));
                Mod.estruendo(w, boca, 0.8f, 2);
                LivingEntity v = mod.rayo(w, p, boca, 0.05);
                if (v != null) {
                    v.invulnerableTime = 0;
                    v.hurtServer(w, w.damageSources().playerAttack(p), 3);
                }
                Mod.aviso(p, "Munición: " + municion(m) + "/100");
                return false;
            });
        }
        return InteractionResult.SUCCESS;
    }
}
