package nap;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

public enum Cosa {
    MOSQUETE("Mosquete", Items.IRON_HOE, "crossbow", 12, 0.02, 80),
    CARABINA("Carabina", Items.STONE_HOE, "crossbow", 10, 0.04, 60),
    RIFLE("Rifle Baker", Items.WOODEN_HOE, "crossbow", 15, 0.005, 120),
    TRABUCO("Trabuco", Items.COPPER_HOE, "crossbow", 4, 0.18, 90),
    PISTOLA("Pistola de chispa", Items.GOLDEN_HOE, "tripwire_hook", 8, 0.07, 40),
    SABLE("Sable", Items.IRON_SWORD),
    ESPADON("Espada de caballero", Items.DIAMOND_SWORD),
    PICA("Pica", Items.IRON_SPEAR),
    LANZA("Lanza de caballería", Items.DIAMOND_SPEAR),
    ALABARDA("Alabarda", Items.IRON_AXE),
    MAZA("Maza de guerra", Items.STONE_AXE),
    HACHA("Hacha de zapador", Items.COPPER_AXE),
    CARTUCHO("Cartucho", Items.PAPER),
    BALA("Bala de cañón", Items.FIREWORK_STAR),
    GRANADA("Granada", Items.CLAY_BALL),
    VENDA("Venda", Items.PAPER),
    BOTIQUIN("Botiquín", Items.SHULKER_SHELL),
    CANON("Cañón", Items.DISPENSER),
    GATLING("Ametralladora Gatling", Items.DROPPER);

    final String nombre, modelo;
    final Item base;
    final float dano;
    final double dispersion;
    final int recarga;

    Cosa(String nombre, Item base) { this(nombre, base, null, 0, 0, 0); }

    Cosa(String nombre, Item base, String modelo, float dano, double dispersion, int recarga) {
        this.nombre = nombre; this.base = base; this.modelo = modelo;
        this.dano = dano; this.dispersion = dispersion; this.recarga = recarga;
    }

    ItemStack crear(int cantidad) {
        ItemStack s = new ItemStack(base, cantidad);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(nombre));
        if (modelo != null) s.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(modelo));
        CompoundTag t = new CompoundTag();
        t.putString("nap", name());
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    static Cosa de(ItemStack s) {
        String id = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr("nap", "");
        for (Cosa c : values()) if (c.name().equals(id)) return c;
        return null;
    }
}
