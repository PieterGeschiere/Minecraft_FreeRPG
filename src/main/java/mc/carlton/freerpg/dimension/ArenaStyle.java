package mc.carlton.freerpg.dimension;

import java.util.Random;
import java.util.function.Supplier;
import org.bukkit.Material;

/**
 * The blocks a Moon Arena is made of. Every arena biome has its own set, all with the same shape. The
 * fighting floor is always paler than the walls, so the boss and its shades stand out in the dark.
 */
enum ArenaStyle {
  SHATTERED(Material.POLISHED_BLACKSTONE_BRICKS, Material.CRACKED_POLISHED_BLACKSTONE_BRICKS,
      Material.BLACKSTONE, Material.CHISELED_POLISHED_BLACKSTONE, Material.POLISHED_BLACKSTONE,
      Material.POLISHED_BLACKSTONE_BRICK_STAIRS, Material.POLISHED_BLACKSTONE_BRICK_SLAB,
      Material.POLISHED_BLACKSTONE_BRICK_WALL, Material.CALCITE, Material.AMETHYST_BLOCK,
      Material.AMETHYST_BLOCK, Material.AMETHYST_CLUSTER, Material.PURPLE_STAINED_GLASS,
      Material.POLISHED_TUFF, Material.TUFF_BRICKS, Material.SOUL_LANTERN, Material.DEEPSLATE),
  ASHEN(Material.TUFF_BRICKS, Material.TUFF, Material.SMOOTH_BASALT, Material.CHISELED_TUFF_BRICKS,
      Material.POLISHED_TUFF, Material.TUFF_BRICK_STAIRS, Material.TUFF_BRICK_SLAB,
      Material.TUFF_BRICK_WALL, Material.CALCITE, Material.SHROOMLIGHT, Material.SHROOMLIGHT,
      Material.LANTERN, Material.ORANGE_STAINED_GLASS, Material.SMOOTH_STONE, Material.ANDESITE,
      Material.LANTERN, Material.TUFF),
  STARSHARD(Material.DEEPSLATE_TILES, Material.CRACKED_DEEPSLATE_TILES, Material.COBBLED_DEEPSLATE,
      Material.CHISELED_DEEPSLATE, Material.POLISHED_DEEPSLATE, Material.DEEPSLATE_TILE_STAIRS,
      Material.DEEPSLATE_TILE_SLAB, Material.DEEPSLATE_TILE_WALL, Material.PURPUR_BLOCK,
      Material.AMETHYST_BLOCK, Material.AMETHYST_BLOCK, Material.AMETHYST_CLUSTER,
      Material.MAGENTA_STAINED_GLASS, Material.PURPUR_BLOCK, Material.PURPUR_PILLAR,
      Material.SOUL_LANTERN, Material.DEEPSLATE),
  BONEWASH(Material.END_STONE_BRICKS, Material.END_STONE, Material.SANDSTONE,
      Material.CHISELED_SANDSTONE, Material.SMOOTH_SANDSTONE, Material.END_STONE_BRICK_STAIRS,
      Material.END_STONE_BRICK_SLAB, Material.END_STONE_BRICK_WALL, Material.POLISHED_DEEPSLATE,
      Material.AMETHYST_BLOCK, Material.AMETHYST_BLOCK, Material.AMETHYST_CLUSTER,
      Material.ORANGE_STAINED_GLASS, Material.SMOOTH_SANDSTONE, Material.CUT_SANDSTONE,
      Material.SOUL_LANTERN, Material.SANDSTONE),
  FROSTVEIL(Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.ANDESITE,
      Material.CHISELED_STONE_BRICKS, Material.POLISHED_ANDESITE, Material.STONE_BRICK_STAIRS,
      Material.STONE_BRICK_SLAB, Material.STONE_BRICK_WALL, Material.SNOW_BLOCK, Material.BLUE_ICE,
      Material.SEA_LANTERN, Material.SOUL_LANTERN, Material.LIGHT_BLUE_STAINED_GLASS,
      Material.POLISHED_DIORITE, Material.DIORITE, Material.SOUL_LANTERN, Material.STONE);

  final Material brick;
  final Material cracked;
  final Material rough;
  final Material chiseled;
  final Material polished;
  final Material stairs;
  final Material slab;
  final Material wall;
  /** Bands on the pillars and the lines on the floor. */
  final Material trim;
  /** On top of the pillars; nobody walks there, so it may be ice. */
  final Material crown;
  /** Set into the dais around the altar. */
  final Material gem;
  /** What stands on the four crystals along the rim. */
  final Material rimTop;
  /** Over the lamps in the floor. */
  final Material glass;
  final Material floor;
  final Material wornFloor;
  final Material lantern;
  final Material foundation;

  ArenaStyle(Material brick, Material cracked, Material rough, Material chiseled, Material polished,
      Material stairs, Material slab, Material wall, Material trim, Material crown, Material gem,
      Material rimTop, Material glass, Material floor, Material wornFloor, Material lantern,
      Material foundation) {
    this.brick = brick;
    this.cracked = cracked;
    this.rough = rough;
    this.chiseled = chiseled;
    this.polished = polished;
    this.stairs = stairs;
    this.slab = slab;
    this.wall = wall;
    this.trim = trim;
    this.crown = crown;
    this.gem = gem;
    this.rimTop = rimTop;
    this.glass = glass;
    this.floor = floor;
    this.wornFloor = wornFloor;
    this.lantern = lantern;
    this.foundation = foundation;
  }

  static ArenaStyle of(String biome) {
    return switch (biome == null ? "" : biome) {
      case "moonfall:ashen_shelf" -> ASHEN;
      case "moonfall:starshard_fields" -> STARSHARD;
      case "moonfall:bonewash_dunes" -> BONEWASH;
      case "moonfall:frostveil_heights" -> FROSTVEIL;
      default -> SHATTERED;
    };
  }

  /** Weathered brick for walls, walkways and rims. */
  Supplier<Material> bricks(Random r) {
    return () -> {
      double d = r.nextDouble();
      return d < 0.16 ? cracked : d < 0.24 ? rough : brick;
    };
  }

  /** The pale sectors of the fighting floor. */
  Supplier<Material> tiles(Random r) {
    return () -> r.nextDouble() < 0.18 ? wornFloor : floor;
  }
}
