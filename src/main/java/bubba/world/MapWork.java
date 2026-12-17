package bubba.world;

import bubba.cpu.GameMemory;

/** The state of the map shown before each stage. */
public final class MapWork {

    public static final int SPRITE_ANIMATIONS = 13, SPRITES = 21, MOVES = 8, TILES = 0x4a;

    private final Actors actors;
    private final GameMemory memory;
    public final MapScroll scroll;
    public final MapParts parts;
    public final MapSplits splits;
    public final MapCycle cycle;
    public final MapCopperSprites copperSprites;
    public final MapBubba bubba;
    public final MapLastPart lastPart;
    public final MapChannels channels;
    public final MapColourTargets colourTargets;
    /** How many sprites there are, minus one. */
    public final MapVariable spriteCount;
    public final MapLines lines;
    public final MapPictures pictures;
    /** How many animated parts there are. */
    public final MapVariable tileCount;
    /** Address of the next animated part placed by the scroll. */
    public final MapVariable nextTile;

    private boolean shown;

    MapWork(GameMemory memory, Actors actors) {
        this.memory = memory;
        this.actors = actors;
        scroll = actors.add(new MapScroll(memory));
        parts = actors.add(new MapParts(memory));
        splits = actors.add(new MapSplits(memory));
        cycle = actors.add(new MapCycle(memory));
        copperSprites = actors.add(new MapCopperSprites(memory));
        bubba = actors.add(new MapBubba(memory));
        lastPart = actors.add(new MapLastPart(memory));
        channels = actors.add(new MapChannels(memory));
        colourTargets = actors.add(new MapColourTargets(memory));
        for (int i = 0; i < SPRITE_ANIMATIONS; i++) {
            actors.add(new MapSpriteAnimation(memory, MapSpriteAnimation.ADDRESS + i * MapSpriteAnimation.SIZE,
                    MapSpriteAnimation.SIZE));
        }
        spriteCount = actors.add(new MapVariable(memory, MapSprite.ADDRESS - 2, 2));
        for (int i = 0; i < SPRITES; i++) {
            actors.add(new MapSprite(memory, MapSprite.ADDRESS + i * MapSprite.SIZE, MapSprite.SIZE));
        }
        for (int i = 0; i < MOVES; i++) {
            actors.add(new MapMove(memory, MapMove.ADDRESS + i * MapMove.SIZE, MapMove.SIZE));
        }
        lines = actors.add(new MapLines(memory));
        pictures = actors.add(new MapPictures(memory));
        tileCount = actors.add(new MapVariable(memory, MapTile.ADDRESS - 2, 2));
        for (int i = 0; i < TILES; i++) {
            actors.add(new MapTile(memory, MapTile.ADDRESS + i * MapTile.SIZE, MapTile.SIZE));
        }
        nextTile = actors.add(new MapVariable(memory, 0x2270, 4));
    }

    /** True once the map is shown (this memory is then the map's, not a stage's). */
    public boolean shown() {
        return shown;
    }

    public void show() {
        shown = true;
    }

    /** The sprite animation at an address (past the last one: a view on the memory there). */
    public MapSpriteAnimation spriteAnimationAt(int address) {
        return actors.owner(address) instanceof MapSpriteAnimation a && a.address == address ? a
                : new MapSpriteAnimation(memory, address, 0);
    }

    public MapSpriteAnimation spriteAnimation(int index) {
        return spriteAnimationAt(MapSpriteAnimation.ADDRESS + index * MapSpriteAnimation.SIZE);
    }

    /** The sprite at an address (past the last one: a view on the memory there). */
    public MapSprite spriteAt(int address) {
        return actors.owner(address) instanceof MapSprite s && s.address == address ? s
                : new MapSprite(memory, address, 0);
    }

    public MapSprite sprite(int index) {
        return spriteAt(MapSprite.ADDRESS + index * MapSprite.SIZE);
    }

    public MapMove move(int index) {
        return (MapMove) actors.owner(MapMove.ADDRESS + index * MapMove.SIZE);
    }

    /** The animated part at an address (past the last one: a view on the memory there). */
    public MapTile tileAt(int address) {
        return actors.owner(address) instanceof MapTile t && t.address == address ? t : new MapTile(memory, address, 0);
    }

    public MapTile tile(int index) {
        return tileAt(MapTile.ADDRESS + index * MapTile.SIZE);
    }
}
