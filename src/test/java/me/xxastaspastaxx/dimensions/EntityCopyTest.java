package me.xxastaspastaxx.dimensions;

import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EntityCopyTest {
  private final LivingEntity source = mock(LivingEntity.class);
  private final LivingEntity replacement = mock(LivingEntity.class);
  private final AttributeInstance health = mock(AttributeInstance.class);
  private final AttributeInstance nextHealth = mock(AttributeInstance.class);

  @BeforeEach
  void prepare() {
    when(source.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
    when(replacement.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
    when(source.getAttribute(Attribute.GENERIC_MAX_HEALTH)).thenReturn(health);
    when(replacement.getAttribute(Attribute.GENERIC_MAX_HEALTH)).thenReturn(nextHealth);
    when(health.getBaseValue()).thenReturn(40d);
    when(health.getValue()).thenReturn(40d);
    when(nextHealth.getValue()).thenReturn(32d);
    when(source.getHealth()).thenReturn(15d);
  }

  private void copy() {
    DimensionsUtils.cloneEntity(source, replacement, List.of(Attribute.values()));
  }

  @Test
  void restoresTheHealthFractionAfterCopyingAttributes() {
    copy();
    var actions = inOrder(nextHealth, replacement);
    actions.verify(nextHealth).setBaseValue(40d);
    actions.verify(replacement).setHealth(12d);
  }

  @Test
  void copiesOnlyTheExplicitNameAndNeverOperatorState() {
    var name = Component.text("Milo");
    when(source.customName()).thenReturn(name);
    copy();
    verify(replacement).customName(name);
    verify(source, never()).name();
    verify(replacement, never()).setOp(anyBoolean());
    verify(replacement).setTicksLived(1);
  }

  @Test
  void existingModifiersAreNotAddedTwice() {
    var duplicate = mock(AttributeModifier.class);
    var fresh = mock(AttributeModifier.class);
    var speed = NamespacedKey.minecraft("speed");
    when(duplicate.getKey()).thenReturn(speed);
    when(fresh.getKey()).thenReturn(NamespacedKey.minecraft("power"));
    when(health.getModifiers()).thenReturn(List.of(duplicate, fresh));
    when(nextHealth.getModifier(speed)).thenReturn(duplicate);
    copy();
    verify(nextHealth, never()).addModifier(duplicate);
    verify(nextHealth).addModifier(fresh);
  }

  @Test
  void missingSharedHealthAttributeLeavesTheSpawnedHealthAlone() {
    when(replacement.getAttribute(Attribute.GENERIC_MAX_HEALTH)).thenReturn(null);
    copy();
    verify(replacement, never()).setHealth(anyDouble());
  }

  @Test
  void modernRegistryKeyClampsOverhealToTheFinalMaximum() {
    var attribute = mock(Attribute.class);
    when(attribute.getKey()).thenReturn(NamespacedKey.minecraft("max_health"));
    when(source.getAttribute(attribute)).thenReturn(health);
    when(replacement.getAttribute(attribute)).thenReturn(nextHealth);
    when(source.getHealth()).thenReturn(55d);
    DimensionsUtils.cloneEntity(source, replacement, List.of(attribute));
    verify(replacement).setHealth(32d);
  }

  @Test
  void zeroHealthMaximumDoesNotProduceNonFiniteHealth() {
    when(health.getValue()).thenReturn(0d);
    copy();
    verify(replacement, never()).setHealth(anyDouble());
  }

  @Test
  void copiesEquipmentAndDropChancesBeforeRestoringHealth() {
    var gear = mock(EntityEquipment.class);
    var next = mock(EntityEquipment.class);
    var item = mock(ItemStack.class);
    when(source.getEquipment()).thenReturn(gear);
    when(replacement.getEquipment()).thenReturn(next);
    when(gear.getItemInMainHand()).thenReturn(item);
    when(gear.getItemInMainHandDropChance()).thenReturn(0.75f);
    copy();
    var actions = inOrder(next, replacement);
    actions.verify(next).setItemInMainHand(item);
    actions.verify(next).setItemInMainHandDropChance(0.75f);
    actions.verify(replacement).setHealth(12d);
  }
}
