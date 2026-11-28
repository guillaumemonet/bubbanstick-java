package bubba.scenes;

import bubba.emu.GameEmulator;
import bubba.emu.MapScreen;
import bubba.engine.Input.Button;
import bubba.engine.Game;
import bubba.engine.Input;
import bubba.engine.Scene;

import java.awt.Color;
import java.awt.Graphics2D;

/**
 * The map before each stage (code 0x532, called by the stage loop at 0x398A): the original
 * routine draws it (see {@link MapScreen}); fire goes on to the stage, as in the original.
 */
public final class MapScene implements Scene {

    private final int stage;
    private final int lives, energy;
    private final byte[] score;
    private MapScreen map;
    private String failure;

    /** Map before stage 1-5, with the player's lives, energy and score so far. */
    public MapScene(int stage, int lives, int energy, byte[] score) {
        this.stage = stage;
        this.lives = lives;
        this.energy = energy;
        this.score = score;
    }

    public MapScene(int stage) {
        this(stage, 3, 6, null);
    }

    @Override
    public void enter(Game game) {
        map = new MapScreen(game.assets(), stage - 1);
        game.music().setVolume(0.8f);
        if (bubba.engine.Settings.sound.music()) {
            game.music().play(game.assets().bytes("music/map.mod"));
        } else {
            game.music().stop();
        }
    }

    @Override
    public void exit(Game game) {
        game.music().stop();
    }

    @Override
    public void update(Game game, Input input) {
        if (input.pressed(Button.CANCEL)) {
            game.scenes().set(new TitleScene());
            return;
        }
        int joy = input.isDown(Button.FIRE) ? GameEmulator.FIRE : 0;
        boolean running;
        try {
            running = failure == null && map.frame(joy);
        } catch (RuntimeException e) {
            failure = e.getMessage();
            System.err.println("map stopped: " + failure);
            running = false;
        }
        if (!running) {
            game.scenes().set(new LevelScene(stage, lives, energy, score));
        }
    }

    @Override
    public void render(Game game, Graphics2D g) {
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, Game.WIDTH, Game.HEIGHT);
        // display window $2C91: 16 pixels right of the standard screen's left edge ($81)
        g.drawImage(map.image(), 0x91 - 0x81, 0, null);
    }
}
