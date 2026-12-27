package me.xxastaspastaxx.dimensions.addons.pastedportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.concurrent.atomic.AtomicReference;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PastedPortalSignTest {
  private final World world = mock(World.class);
  private final Location point = new Location(world, 9, -17, 8);
  private final Block block = mock(Block.class);
  private final Sign sign = mock(Sign.class);
  private final CustomPortal portal = mock(CustomPortal.class);
  private final PortalGeometry template = mock(PortalGeometry.class);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CustomPortalManager types = mock(CustomPortalManager.class);
  private final AtomicReference<Material> material = new AtomicReference<>(Material.OAK_WALL_SIGN);
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    dimensions.when(Dimensions::getCustomPortalManager).thenReturn(types);
    when(block.getType()).thenAnswer(call -> material.get());
    when(block.getWorld()).thenReturn(world);
    when(block.getLocation()).thenReturn(point);
    when(block.getState()).thenReturn(sign);
    doAnswer(
            call -> {
              material.set(call.getArgument(0));
              return null;
            })
        .when(block)
        .setType(any(), eq(false));
    var side = mock(SignSide.class);
    when(sign.getSide(Side.FRONT)).thenReturn(side);
    when(side.line(0)).thenReturn(Component.text("[DIMENSIONS]"));
    when(side.line(1)).thenReturn(Component.text("portal"));
    when(types.getCustomPortal("portal")).thenReturn(portal);
    when(portal.isEnabled()).thenReturn(true);
    when(portal.isAllowedWorld(world)).thenReturn(true);
    PortalGeometry.setCustomGeometry(portal, template);
  }

  @AfterEach
  void tearDown() {
    PortalGeometry.resetCustomGeometries();
    dimensions.close();
    bukkit.close();
  }

  @Test
  void missingDisabledAndDisallowedTypesNeverTouchTheMarker() {
    when(types.getCustomPortal("portal")).thenReturn(null, portal);
    assertFalse(PastedPortalSign.ignite(block, null));
    when(portal.isEnabled()).thenReturn(false);
    assertFalse(PastedPortalSign.ignite(block, null));
    when(portal.isEnabled()).thenReturn(true);
    when(portal.isAllowedWorld(world)).thenReturn(false);
    assertFalse(PastedPortalSign.ignite(block, null));
    verify(block, never()).setType(any(), anyBoolean());
    verifyNoInteractions(manager);
  }

  @Test
  void invalidFrameOrCancelledEventRestoresTheSign() {
    assertFalse(PastedPortalSign.ignite(block, null));
    verify(sign).update(true, false);
    material.set(Material.OAK_WALL_SIGN);
    when(template.getPortal(portal, point)).thenReturn(template);
    try (var construction = mockConstruction(CompletePortal.class)) {
      assertFalse(PastedPortalSign.ignite(block, null));
      verify(manager).createNew(any(), isNull(), eq(CustomPortalIgniteCause.PLUGIN), isNull());
      verify(sign, times(2)).update(true, false);
    }
  }

  @Test
  void anEventReplacementIsNotOverwritten() {
    when(template.getPortal(portal, point)).thenReturn(template);
    when(manager.createNew(any(), any(), any(), any()))
        .thenAnswer(
            call -> {
              material.set(Material.STONE);
              return null;
            });
    try (var construction = mockConstruction(CompletePortal.class)) {
      assertFalse(PastedPortalSign.ignite(block, null));
      verify(sign, never()).update(anyBoolean(), anyBoolean());
    }
  }

  @Test
  void aSuccessfulPasteKeepsTheSignClearedAndPassesTheActor() {
    var actor = mock(Player.class);
    when(template.getPortal(portal, point))
        .thenAnswer(
            call -> {
              assertEquals(Material.AIR, material.get());
              return template;
            });
    when(manager.createNew(any(), eq(actor), eq(CustomPortalIgniteCause.PLUGIN), isNull()))
        .thenAnswer(call -> call.getArgument(0));
    try (var construction = mockConstruction(CompletePortal.class)) {
      assertTrue(PastedPortalSign.ignite(block, actor));
      verify(sign, never()).update(anyBoolean(), anyBoolean());
    }
  }
}
