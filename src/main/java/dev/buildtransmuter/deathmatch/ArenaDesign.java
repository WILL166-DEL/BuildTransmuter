package dev.buildtransmuter.deathmatch;

import dev.buildtransmuter.core.Hashing;

/**
 * The plan of the arena: a round colosseum split into five sectors, one per conversion mode, each with a giant
 * sculpture. Everything is worked out from shapes, so it is the same in every world. Nothing here touches Minecraft.
 *
 * <p>Positions are relative to the middle of the floor. y = 0 is the floor itself and y = 1 is where players stand.
 */
public final class ArenaDesign {
	/** Blocks from the middle to the edge of the plan, including the stands. */
	public static final int RADIUS = 66;
	public static final int BOTTOM = -1;
	public static final int TOP = 46;
	/** Inside of the wall. */
	public static final double WALL = 46.5;
	/** Distance of the spawn circle from the middle. Nothing is built on it. */
	public static final int SPAWN_RADIUS = 42;

	private static final int WIDTH = RADIUS * 2 + 1;
	private static final int LAYERS = TOP - BOTTOM + 1;
	private static final int SECTORS = 5;
	private static final double SCULPTURE_RADIUS = 30.5;
	private static final double DAIS = 9.0;
	private static final int CORE_HEIGHT = 30;
	private static final double HALO = 14.0;
	private static final double RIM = 62.0;

	private static final ArenaTile[] GLASS = {
			ArenaTile.RED_GLASS, ArenaTile.ORANGE_GLASS, ArenaTile.BLUE_GLASS, ArenaTile.LIME_GLASS, ArenaTile.PURPLE_GLASS
	};
	private static final ArenaTile[] WOOL = {
			ArenaTile.RED_WOOL, ArenaTile.ORANGE_WOOL, ArenaTile.BLUE_WOOL, ArenaTile.GREEN_WOOL, ArenaTile.PURPLE_WOOL
	};

	private static ArenaDesign instance;

	private final ArenaTile[] tiles = new ArenaTile[WIDTH * WIDTH * LAYERS];

	/** A shape in a sculpture's own space: u points away from the middle of the arena, v along the wall. */
	private interface Shape {
		ArenaTile at(double u, double y, double v);
	}

	private ArenaDesign() {
		java.util.Arrays.fill(this.tiles, ArenaTile.AIR);
		this.floor();
		this.dais();
		this.wall();
		this.stands();
		this.towers();
		this.gates();
		this.lookouts();
		this.ruins();
		this.sculpture(0, ArenaDesign::sword);
		this.sculpture(1, ArenaDesign::apple);
		this.sculpture(2, ArenaDesign::helmet);
		this.sculpture(3, ArenaDesign::torch);
		this.sculpture(4, ArenaDesign::crystals);
		this.core();
		this.ribs();
	}

	public static synchronized ArenaDesign get() {
		if (instance == null) {
			instance = new ArenaDesign();
		}

		return instance;
	}

	public ArenaTile tileAt(int x, int y, int z) {
		if (Math.abs(x) > RADIUS || Math.abs(z) > RADIUS || y < BOTTOM || y > TOP) {
			return ArenaTile.AIR;
		}

		return this.tiles[index(x, y, z)];
	}

	// ---- Ground ---------------------------------------------------------------------------------

	private void floor() {
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				double r = Math.hypot(x, z);
				this.set(x, -1, z, ArenaTile.DEEPSLATE);
				this.set(x, 0, z, ArenaTile.DEEPSLATE);

				if (r > WALL) {
					continue;
				}

				int sector = sector(x, z);
				double fromMiddle = sideways(sector * 72 - 90, x, z);
				double fromEdge = Math.min(Math.abs(sideways(sector * 72 - 54, x, z)), Math.abs(sideways(sector * 72 - 126, x, z)));
				this.set(x, 0, z, paving(x, z, r, sector));

				if (ring(r, 11.5, 0.5) || ring(r, 20, 0.5) || ring(r, 38, 0.5) || ring(r, 45.5, 1.0)) {
					this.set(x, 0, z, noise(x, 0, z, 9) == 0 ? ArenaTile.GILDED : ArenaTile.BLACKSTONE);
				}

				// A river of lava under glass.
				if (r > 13.5 && r < 17.5) {
					this.set(x, 0, z, r < 14.5 || r > 16.5 ? ArenaTile.BLACKSTONE_BRICKS : ArenaTile.ORANGE_GLASS);
					this.set(x, -1, z, r < 14.5 || r > 16.5 ? ArenaTile.DEEPSLATE : ArenaTile.LAVA);
				}

				// Borders between the sectors, and a lit path to each sculpture.
				if (r > 20 && r < 45 && fromEdge < 0.55) {
					this.set(x, 0, z, ArenaTile.GOLD);
				} else if (r > 18 && r < 25 && Math.abs(fromMiddle) < 0.55) {
					this.lit(x, 0, z, GLASS[sector]);
				}

				if (ring(r, SPAWN_RADIUS, 0.5)) {
					this.lit(x, 0, z, GLASS[sector]);
				}
			}
		}
	}

	private static ArenaTile paving(int x, int z, double r, int sector) {
		int roll = noise(x, 1, z, 10);

		// Each sculpture's surroundings spread into the floor and fade out.
		double[] middle = sculptureCenter(sector);
		double near = Math.hypot(x - middle[0], z - middle[1]);

		if (near < 11 && near + noise(x, 2, z, 50) / 10.0 < 11.5) {
			return switch (sector) {
				case 0 -> roll < 5 ? ArenaTile.NETHER_BRICKS : roll < 8 ? ArenaTile.RED_NETHER_BRICKS : ArenaTile.BLACKSTONE_BRICKS;
				case 1 -> roll < 5 ? ArenaTile.SANDSTONE : roll < 8 ? ArenaTile.CUT_SANDSTONE : ArenaTile.HONEYCOMB;
				case 2 -> roll < 5 ? ArenaTile.DARK_PRISMARINE : roll < 8 ? ArenaTile.PRISMARINE_BRICKS : ArenaTile.PRISMARINE;
				case 3 -> roll < 5 ? ArenaTile.MOSS : roll < 8 ? ArenaTile.MOSSY_BRICKS : ArenaTile.OXIDIZED_COPPER;
				default -> roll < 5 ? ArenaTile.OBSIDIAN : roll < 8 ? ArenaTile.AMETHYST : ArenaTile.CRYING_OBSIDIAN;
			};
		}

		if (r < 11) {
			return ArenaTile.BLACKSTONE_BRICKS;
		}

		// Alternating bands, a little worn.
		if (roll == 0) {
			return ArenaTile.CRACKED_TILES;
		}

		return ((int) r / 3) % 2 == 0 ? ArenaTile.DEEPSLATE_TILES : roll < 3 ? ArenaTile.DEEPSLATE_BRICKS : ArenaTile.DEEPSLATE;
	}

	/** The raised stage in the middle, where every match ends. */
	private void dais() {
		for (int x = -11; x <= 11; x++) {
			for (int z = -11; z <= 11; z++) {
				double r = Math.hypot(x, z);

				if (r > DAIS + 1.6) {
					continue;
				}

				if (r > DAIS) {
					this.set(x, 1, z, ArenaTile.BLACKSTONE_SLAB);
					continue;
				}

				int sector = sector(x, z);
				double spoke = Math.abs(sideways(sector * 72 - 90, x, z));
				this.set(x, 1, z, ArenaTile.BLACKSTONE_BRICKS);

				if (r > 7.6) {
					this.set(x, 1, z, ArenaTile.GOLD);
				} else if (r > 3 && spoke < (7.6 - r) * 0.34 + 0.3) {
					// A five-pointed star, one point per mode.
					this.lit(x, 1, z, GLASS[sector]);
				} else if (ring(r, 2.6, 0.55)) {
					this.set(x, 1, z, ArenaTile.GOLD);
				} else if (r < 2.1) {
					this.lit(x, 1, z, ArenaTile.WHITE_GLASS);
				}
			}
		}
	}

	// ---- Colosseum ------------------------------------------------------------------------------

	private void wall() {
		this.eachColumn(WALL, 50.0, (x, z, r, angle) -> {
			int sector = sector(x, z);
			double bay = Math.floorMod((int) Math.round(angle * 10), 120) / 10.0; // 30 bays of 12 degrees
			double fromPillar = Math.min(bay, 12 - bay) * Math.PI / 180 * r;
			boolean pillar = fromPillar < 1.1;
			boolean front = r < 47.6;

			for (int y = 1; y <= 10; y++) {
				ArenaTile tile = y <= 2 ? ArenaTile.BLACKSTONE_BRICKS : noise(x, y, z, 8) == 0 ? ArenaTile.CRACKED_BRICKS : ArenaTile.DEEPSLATE_BRICKS;

				if (pillar) {
					tile = y == 1 || y == 8 ? ArenaTile.CHISELED_BLACKSTONE : ArenaTile.BLACKSTONE;

					if (front && y == 5 && fromPillar < 0.6) {
						tile = ArenaTile.SHROOMLIGHT;
					}
				} else if (front && y >= 3 && y <= 7 - (fromPillar < 2.0 ? 1 : 0)) {
					continue; // An arched niche...
				} else if (!front && r < 48.8 && y >= 3 && y <= 7 && fromPillar > 2.2) {
					this.lit(x, y, z, y == 5 ? ArenaTile.BLACK_GLASS : GLASS[sector]); // ...with a stained glass window.
					continue;
				}

				if (y == 9) {
					tile = front ? ArenaTile.GOLD : ArenaTile.BLACKSTONE;
				} else if (y == 10) {
					tile = front ? ArenaTile.BLACKSTONE_SLAB : ArenaTile.BLACKSTONE;
				}

				this.set(x, y, z, tile);
			}

			if (r > 48.8) {
				this.set(x, 4, z, ArenaTile.SEA_LANTERN); // Lights up the windows from behind.
			}
		});
	}

	private void stands() {
		this.eachColumn(50.0, RIM, (x, z, r, angle) -> {
			int step = (int) (r - 50.0);
			int top = 10 + step;
			int sector = sector(x, z);
			boolean aisle = Math.floorMod((int) Math.round(angle), 24) <= 1;

			for (int y = Math.max(1, top - 3); y <= top; y++) {
				this.set(x, y, z, ArenaTile.DEEPSLATE_BRICKS);
			}

			if (aisle) {
				this.set(x, top, z, step % 4 == 1 ? ArenaTile.SHROOMLIGHT : ArenaTile.BLACKSTONE);
			} else if (step % 2 == 0) {
				this.set(x, top, z, noise(x, 3, z, 4) == 0 ? WOOL[sector] : ArenaTile.DARK_OAK);
			} else {
				this.set(x, top + 1, z, ArenaTile.DEEPSLATE_SLAB);
			}
		});

		// The outer wall: tall windows under a gold band and battlements.
		this.eachColumn(RIM, RIM + 2.5, (x, z, r, angle) -> {
			double bay = Math.floorMod((int) Math.round(angle * 10), 90) / 10.0;
			boolean window = bay > 3 && bay < 7.5;

			for (int y = 1; y <= 30; y++) {
				if (window && y >= 23 && y <= (bay > 4 && bay < 6.5 ? 27 : 26)) {
					continue;
				}

				this.set(x, y, z, y == 22 || y == 29 ? ArenaTile.GOLD : y == 30 ? ArenaTile.BLACKSTONE
						: noise(x, y, z, 7) == 0 ? ArenaTile.CRACKED_BRICKS : ArenaTile.DEEPSLATE_BRICKS);
			}

			if (!window) {
				this.set(x, 31, z, ArenaTile.BLACKSTONE);
				this.set(x, 32, z, ArenaTile.BLACKSTONE_SLAB);
			}
		});
	}

	/** Ten towers around the rim. Five carry the ribs; the other five stand behind the sculptures with a banner. */
	private void towers() {
		for (int i = 0; i < 10; i++) {
			double angle = Math.toRadians(i * 36 - 90);
			double cx = Math.cos(angle) * (RIM - 0.5);
			double cz = Math.sin(angle) * (RIM - 0.5);
			int sector = i / 2;
			boolean behindSculpture = i % 2 == 0;
			int height = behindSculpture ? 40 : 36;

			for (int x = (int) cx - 5; x <= cx + 5; x++) {
				for (int z = (int) cz - 5; z <= cz + 5; z++) {
					double d = Math.hypot(x - cx, z - cz);

					for (int y = 1; y <= TOP; y++) {
						double size = y < height - 4 ? 3.2 : y < height - 2 ? 4.0 : Math.max(0, 3.4 - (y - height + 2) * 0.42);

						if (d > size || Math.abs(x) > RADIUS || Math.abs(z) > RADIUS) {
							continue;
						}

						if (y >= height - 2) {
							this.set(x, y, z, d < size - 1.2 ? ArenaTile.SEA_LANTERN : behindSculpture ? GLASS[sector] : ArenaTile.GOLD);
						} else if (y >= height - 4) {
							this.set(x, y, z, ArenaTile.GOLD);
						} else {
							this.set(x, y, z, y % 6 == 0 ? ArenaTile.CHISELED_BLACKSTONE : ArenaTile.BLACKSTONE_BRICKS);
						}
					}
				}
			}

			if (behindSculpture) {
				this.banner(i * 36 - 90, sector);
			}
		}
	}

	private void banner(double degrees, int sector) {
		double angle = Math.toRadians(degrees);

		for (int v = -3; v <= 3; v++) {
			for (int y = 20 + Math.max(0, 3 - Math.abs(v)) * -1; y <= 34; y++) {
				double r = RIM - 4.4;
				int x = (int) Math.round(Math.cos(angle) * r - Math.sin(angle) * v);
				int z = (int) Math.round(Math.sin(angle) * r + Math.cos(angle) * v);
				boolean edge = Math.abs(v) == 3 || y == 34;
				boolean emblem = Math.abs(v) + Math.abs(y - 28) <= 2;
				this.set(x, y, z, edge ? ArenaTile.YELLOW_WOOL : emblem ? ArenaTile.WHITE_WOOL : WOOL[sector]);
			}
		}
	}

	// ---- Cover ----------------------------------------------------------------------------------

	/** Two columns with burning bowls on either side of the path to each sculpture. */
	private void gates() {
		for (int sector = 0; sector < SECTORS; sector++) {
			int s = sector;

			this.shape(sector, 21.5, 11, (u, y, v) -> {
				double d = Math.hypot(u, Math.abs(v) - 7.5);

				if (y > 11) {
					return null;
				}

				return switch ((int) y) {
					case 1, 9 -> d < 1.9 ? ArenaTile.CHISELED_TUFF : null;
					case 10 -> d < 2.5 ? d < 1.5 ? ArenaTile.SHROOMLIGHT : ArenaTile.GOLD : null;
					case 11 -> d < 1.5 ? GLASS[s] : null;
					default -> d < 1.2 ? y == 5 ? ArenaTile.GOLD : ArenaTile.TUFF_BRICKS : null;
				};
			});
		}
	}

	/** High ground on the borders between sectors: three jumps up, with low walls to hide behind. */
	private void lookouts() {
		for (int i = 0; i < SECTORS; i++) {
			double angle = Math.toRadians(i * 72 - 54);
			double cx = Math.cos(angle) * 33;
			double cz = Math.sin(angle) * 33;

			for (int x = (int) cx - 7; x <= cx + 7; x++) {
				for (int z = (int) cz - 7; z <= cz + 7; z++) {
					double d = Math.hypot(x - cx, z - cz);
					int height = d < 3.2 ? 3 : d < 4.4 ? 2 : d < 5.6 ? 1 : 0;

					for (int y = 1; y <= height; y++) {
						this.set(x, y, z, y == 3 && d < 1.2 ? ArenaTile.GOLD : y == height ? ArenaTile.TUFF : ArenaTile.TUFF_BRICKS);
					}

					// Four corner stones with lanterns.
					double diagonal = Math.abs(Math.abs(x - cx) - Math.abs(z - cz));

					if (d > 2.3 && d < 3.2 && diagonal < 0.8) {
						this.set(x, 4, z, ArenaTile.CHISELED_TUFF);
						this.set(x, 5, z, ArenaTile.SOUL_LANTERN);
					}
				}
			}
		}
	}

	/** Broken columns and fallen stones between the lava ring and the lookouts. */
	private void ruins() {
		for (int i = 0; i < 10; i++) {
			double angle = Math.toRadians(i * 36 - 90 + (i % 2 == 0 ? 25 : 18));
			double r = i % 2 == 0 ? 37 : 24;
			int cx = (int) Math.round(Math.cos(angle) * r);
			int cz = (int) Math.round(Math.sin(angle) * r);
			int height = 3 + noise(cx, 4, cz, 4);

			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					boolean corner = dx != 0 && dz != 0;
					int top = corner ? 1 : height - noise(cx + dx, 5, cz + dz, 3);

					for (int y = 1; y <= top; y++) {
						this.set(cx + dx, y, cz + dz, y == 1 ? ArenaTile.CHISELED_TUFF : noise(cx + dx, y, cz + dz, 4) == 0 ? ArenaTile.TUFF : ArenaTile.TUFF_BRICKS);
					}
				}
			}

			// The part that broke off lies beside it.
			double along = angle + (i % 2 == 0 ? Math.PI / 2 : -Math.PI / 2);

			for (int step = 3; step <= 6; step++) {
				int x = cx + (int) Math.round(Math.cos(along) * step);
				int z = cz + (int) Math.round(Math.sin(along) * step);

				if (Math.hypot(x, z) < 39) {
					this.set(x, 1, z, ArenaTile.TUFF_BRICKS);

					if (step == 4 || step == 5) {
						this.set(x, 2, z, ArenaTile.TUFF);
					}
				}
			}
		}
	}

	// ---- Sculptures -----------------------------------------------------------------------------

	private void sculpture(int sector, Shape shape) {
		this.shape(sector, SCULPTURE_RADIUS, 10, shape);
	}

	/** Weapons: a giant sword driven into cracked, glowing rock. */
	private static ArenaTile sword(double u, double y, double v) {
		double side = Math.abs(v);
		double thick = Math.abs(u);

		if (y >= 30) {
			return Math.hypot(Math.hypot(u, v), y - 32) < 2.4 ? ArenaTile.REDSTONE : null;
		}

		if (y >= 24) {
			return side < 1.6 && thick < 1.6 ? (int) y % 2 == 0 ? ArenaTile.RED_WOOL : ArenaTile.DARK_OAK : null;
		}

		if (y >= 21) {
			// The guard, with its ends bent down towards the blade.
			double drop = side > 6.5 ? 1 : 0;
			return side < 9 && thick < 1.6 && y + drop >= 22 - (side < 3 ? 1 : 0) && y + drop <= 23
					? side > 7.6 ? ArenaTile.REDSTONE : ArenaTile.GOLD : null;
		}

		double mound = 6.8 - y * 1.25 - noise((int) Math.round(u), 7, (int) Math.round(v), 10) / 10.0;

		if (Math.hypot(u, v) < mound) {
			return noise((int) Math.round(u * 3), (int) y, (int) Math.round(v * 3), 4) == 0 ? ArenaTile.MAGMA_LOOK : ArenaTile.BLACKSTONE;
		}

		// The blade narrows towards the rock, with a glowing groove down the middle.
		double half = y < 7 ? 2.2 + y * 0.22 : 3.7;

		if (side < half && thick < (side > half - 1.1 ? 0.7 : 1.3)) {
			return side < 0.7 ? ArenaTile.RED_GLASS_LIT : side > half - 1.1 ? ArenaTile.QUARTZ : ArenaTile.IRON;
		}

		return null;
	}

	/** Food: a giant golden apple on a plate. */
	private static ArenaTile apple(double u, double y, double v) {
		double flat = Math.hypot(u, v);

		if (y <= 2) {
			return flat < (y == 1 ? 5.3 : 3.6) ? y == 1 && flat > 4.2 ? ArenaTile.GOLD : ArenaTile.QUARTZ : null;
		}

		if (y >= 13 && y <= 17 && Math.hypot(u - (y - 13) * 0.3, v) < 0.9) {
			return ArenaTile.DARK_OAK;
		}

		if (y >= 15 && y <= 16 && v > 0 && v < 6 && Math.abs(u) < 2.4 - Math.abs(v - 3) * 0.75) {
			return Math.abs(u) < 0.5 ? ArenaTile.GREEN_WOOL : ArenaTile.LIME;
		}

		// Widest above the middle, with a dip at the stem.
		double h = (y - 8.6) / 6.0;
		double width = Math.abs(h) > 1 ? 0 : 6.6 * Math.sqrt(1 - h * h) * (1 + 0.10 * h);

		if (flat >= width || y >= 14 && flat < 1.6) {
			return null;
		}

		if (v < -1.5 && u < -1 && h > 0.25 && h < 0.72 && v > -3.9) {
			return ArenaTile.WHITE_WOOL; // Shine
		}

		return h < -0.45 ? ArenaTile.HONEYCOMB : noise((int) Math.round(u), (int) y, (int) Math.round(v), 5) == 0 ? ArenaTile.YELLOW : ArenaTile.GOLD;
	}

	/** Armoury: a giant helmet with glowing eyes. It is hollow, with a way in at the back. */
	private static ArenaTile helmet(double u, double y, double v) {
		double side = Math.abs(v);
		double flat = Math.hypot(u, v);
		double size = 6.4;
		double d = y <= 8 ? flat : Math.hypot(flat, (y - 8) * 1.1);

		// The plume runs over the top from front to back.
		double arc = Math.hypot(u, (y - 8) * 1.0);

		if (side < 1.1 && y > 8 && arc > 5.6 && arc < (u > 0 ? 9.4 : 8.2)) {
			return side < 0.5 ? ArenaTile.BLUE_WOOL : ArenaTile.LIGHT_BLUE_WOOL;
		}

		if (side < 1.1 && u > 6 && u < 9 && y > 3 && y <= 8) {
			return side < 0.5 ? ArenaTile.BLUE_WOOL : ArenaTile.LIGHT_BLUE_WOOL;
		}

		if (d > size || d < size - 1.5) {
			return null;
		}

		if (u > 0 && side < 1.6 && y <= 3) {
			return null; // Way in
		}

		if (u < 0) {
			if (y >= 7 && y <= 8 && side < 4.4) {
				return side < 0.9 ? ArenaTile.DIAMOND : side < 3.6 ? ArenaTile.BLUE_GLASS_LIT : ArenaTile.BLACK;
			}

			if (y >= 2 && y <= 5 && side < 3.4) {
				return (int) Math.round(v) % 2 == 0 ? ArenaTile.IRON : ArenaTile.BLACK;
			}
		}

		if (y == 1 || y == 9 || side < 0.6 && y > 9) {
			return ArenaTile.DIAMOND;
		}

		return noise((int) Math.round(u), (int) y, (int) Math.round(v), 6) == 0 ? ArenaTile.LIGHT_GRAY : ArenaTile.IRON;
	}

	/** Utility: a giant torch standing in a copper cogwheel. */
	private static ArenaTile torch(double u, double y, double v) {
		double flat = Math.hypot(u, v);

		if (y <= 2) {
			double angle = Math.atan2(v, u);
			double rim = y == 1 && Math.cos(angle * 8) > 0.1 ? 7.2 : 5.6;

			if (flat < rim && flat > 3.4) {
				return y == 2 ? ArenaTile.OXIDIZED_COPPER : ArenaTile.COPPER;
			}
		}

		if (y <= 15) {
			if (Math.abs(u) > 1.6 || Math.abs(v) > 1.6) {
				return null;
			}

			return y == 5 || y == 11 ? ArenaTile.COPPER : Math.abs(u) > 0.6 && Math.abs(v) > 0.6 ? ArenaTile.DARK_OAK : ArenaTile.SPRUCE;
		}

		if (y <= 18) {
			return Math.abs(u) < 2.4 && Math.abs(v) < 2.4 ? y == 16 ? ArenaTile.COAL : ArenaTile.SHROOMLIGHT : null;
		}

		// Flames, leaning a little and getting thinner.
		double t = (y - 18) / 9.0;
		double lean = Math.sin(y * 0.7) * 0.9 * t;
		double size = 2.9 * (1 - t) * (1 + 0.25 * Math.sin(y * 1.7));
		double d = Math.hypot(u - lean, v + lean * 0.6);

		if (t > 1 || d > size) {
			return null;
		}

		return d < size * 0.45 ? ArenaTile.SHROOMLIGHT : t > 0.6 ? ArenaTile.RED_GLASS : d < size * 0.75 ? ArenaTile.YELLOW_GLASS : ArenaTile.ORANGE_GLASS;
	}

	/** Ore: a cluster of glowing crystals growing out of a rock full of ore. */
	private static ArenaTile crystals(double u, double y, double v) {
		// Each crystal: foot u, foot v, lean u, lean v, length, thickness
		double[][] spikes = {
				{0, 0, 0.04, -0.06, 21, 2.7}, {-2.5, 2.5, -0.30, 0.36, 14, 1.9}, {2.0, -2.8, 0.22, -0.50, 15, 2.0},
				{2.5, 2.8, 0.42, 0.42, 11, 1.6}, {-3.0, -2.2, -0.48, -0.34, 10, 1.6}, {-3.6, 0.6, -0.70, 0.05, 7, 1.3}
		};

		for (int i = 0; i < spikes.length; i++) {
			double[] s = spikes[i];
			double t = y / s[4];

			if (t > 1) {
				continue;
			}

			double size = s[5] * (t < 0.65 ? 1 : (1 - t) / 0.35);
			double d = Math.hypot(u - s[0] - s[2] * y, v - s[1] - s[3] * y);

			if (d <= Math.max(size, 0.55)) {
				boolean pink = i % 2 == 1;
				return d < size - 1.3 ? ArenaTile.PEARL_LIGHT : pink ? ArenaTile.MAGENTA_GLASS
						: noise((int) Math.round(u), (int) y, (int) Math.round(v), 4) == 0 ? ArenaTile.AMETHYST : ArenaTile.PURPLE_GLASS;
			}
		}

		double mound = 6.6 - y * 1.5 - noise((int) Math.round(u), 8, (int) Math.round(v), 10) / 9.0;

		if (Math.hypot(u, v) < mound) {
			return switch (noise((int) Math.round(u), (int) y + 20, (int) Math.round(v), 9)) {
				case 0 -> ArenaTile.DIAMOND_ORE;
				case 1 -> ArenaTile.EMERALD_ORE;
				case 2 -> ArenaTile.GOLD_ORE;
				case 3 -> ArenaTile.AMETHYST;
				default -> ArenaTile.OBSIDIAN;
			};
		}

		return null;
	}

	// ---- Sky ------------------------------------------------------------------------------------

	/** The scanner core: a floating crystal inside a halo with the five mode colours. */
	private void core() {
		for (int x = -18; x <= 18; x++) {
			for (int z = -18; z <= 18; z++) {
				double r = Math.hypot(x, z);
				int sector = sector(x, z);

				for (int y = CORE_HEIGHT - 9; y <= CORE_HEIGHT + 9; y++) {
					int h = Math.abs(y - CORE_HEIGHT);
					int diamond = Math.abs(x) + Math.abs(z) + (int) Math.ceil(h * 0.72);

					if (diamond <= 6) {
						boolean edge = diamond == 6 && (x == 0 || z == 0);
						this.set(x, y, z, diamond <= 3 ? ArenaTile.SEA_LANTERN : edge ? ArenaTile.GOLD : ArenaTile.CYAN_GLASS);
					}

					double tube = Math.hypot(r - HALO, y - CORE_HEIGHT);

					if (tube < 1.7) {
						double fromEdge = Math.abs(sideways(sector * 72 - 54, x, z));
						double fromOther = Math.abs(sideways(sector * 72 - 126, x, z));
						boolean joint = Math.min(fromEdge, fromOther) < 1.6;
						this.set(x, y, z, joint ? ArenaTile.GOLD : tube < 0.8 ? ArenaTile.SEA_LANTERN : GLASS[sector]);
					}
				}
			}
		}
	}

	/** Five arches from the rim towers up to the halo. */
	private void ribs() {
		for (int i = 0; i < SECTORS; i++) {
			double angle = Math.toRadians(i * 72 - 54);

			for (double r = HALO + 1; r < RIM - 2; r += 0.25) {
				double t = (r - HALO) / (RIM - HALO);
				double y = CORE_HEIGHT + 9 * Math.sin(Math.PI * Math.min(1, t * 1.08)) + 2 * t;

				for (int v = -1; v <= 1; v++) {
					int x = (int) Math.round(Math.cos(angle) * r - Math.sin(angle) * v);
					int z = (int) Math.round(Math.sin(angle) * r + Math.cos(angle) * v);
					boolean light = v == 0 && (int) r % 6 == 0;
					this.set(x, (int) Math.round(y), z, light ? ArenaTile.SHROOMLIGHT : v == 0 ? ArenaTile.GOLD : ArenaTile.BLACKSTONE);

					if (v == 0) {
						this.set(x, (int) Math.round(y) + 1, z, ArenaTile.BLACKSTONE);
					}
				}
			}
		}
	}

	// ---- Helpers --------------------------------------------------------------------------------

	private interface Column {
		void build(int x, int z, double r, double angle);
	}

	private void eachColumn(double from, double to, Column column) {
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				double r = Math.hypot(x, z);

				if (r >= from && r < to) {
					column.build(x, z, r, (Math.toDegrees(Math.atan2(z, x)) + 360 + 90) % 360);
				}
			}
		}
	}

	/** Fills a shape around a point on a sector's middle line. Every block is looked up, so turning leaves no gaps. */
	private void shape(int sector, double distance, int reach, Shape shape) {
		double angle = Math.toRadians(sector * 72 - 90);
		double cx = Math.cos(angle) * distance;
		double cz = Math.sin(angle) * distance;

		for (int x = (int) Math.floor(cx) - reach; x <= cx + reach; x++) {
			for (int z = (int) Math.floor(cz) - reach; z <= cz + reach; z++) {
				double u = (x - cx) * Math.cos(angle) + (z - cz) * Math.sin(angle);
				double v = (z - cz) * Math.cos(angle) - (x - cx) * Math.sin(angle);

				for (int y = 1; y <= 36; y++) {
					ArenaTile tile = shape.at(u, y, v);

					if (tile != null) {
						this.set(x, y, z, tile);
					}
				}
			}
		}
	}

	/** Coloured glass with a light under it. */
	private void lit(int x, int y, int z, ArenaTile glass) {
		this.set(x, y, z, glass);
		this.set(x, y - 1, z, this.tileAt(x, y - 1, z) == ArenaTile.AIR ? ArenaTile.AIR : y <= 1 ? ArenaTile.SEA_LANTERN : this.tileAt(x, y - 1, z));
	}

	private void set(int x, int y, int z, ArenaTile tile) {
		if (Math.abs(x) <= RADIUS && Math.abs(z) <= RADIUS && y >= BOTTOM && y <= TOP) {
			this.tiles[index(x, y, z)] = tile;
		}
	}

	private static int index(int x, int y, int z) {
		return ((x + RADIUS) * WIDTH + z + RADIUS) * LAYERS + y - BOTTOM;
	}

	/** 0 to 4. The middle of sector 0 points north, and the rest follow clockwise. */
	static int sector(double x, double z) {
		double degrees = (Math.toDegrees(Math.atan2(z, x)) + 90 + 36 + 720) % 360;
		return (int) (degrees / 72) % SECTORS;
	}

	static double[] sculptureCenter(int sector) {
		double angle = Math.toRadians(sector * 72 - 90);
		return new double[] {Math.cos(angle) * SCULPTURE_RADIUS, Math.sin(angle) * SCULPTURE_RADIUS};
	}

	/** Distance from a line that starts in the middle, or a huge number behind it. */
	private static double sideways(double degrees, double x, double z) {
		double angle = Math.toRadians(degrees);
		double forward = x * Math.cos(angle) + z * Math.sin(angle);
		return forward < 0 ? 1000 : z * Math.cos(angle) - x * Math.sin(angle);
	}

	private static boolean ring(double r, double at, double half) {
		return Math.abs(r - at) < half;
	}

	private static int noise(int x, int y, int z, int bound) {
		return (int) Long.remainderUnsigned(Hashing.mix(x * 341873128712L + y * 42317861L + z * 132897987541L), bound);
	}
}
