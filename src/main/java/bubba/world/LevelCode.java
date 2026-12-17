package bubba.world;

/**
 * The routines of a level that its data names by address: the scripts of the objects, the
 * particles and the block animations each call them with their own arguments.
 */
public interface LevelCode {

    /**
     * A routine called by an animation or behaviour script for the object o; {@code script} =
     * the script position after the operand. Returns where the script goes on.
     */
    int script(int routine, Actor o, int script);

    /** The callback of a particle, once per frame. */
    void particle(int routine, Particle particle);

    /** The callback of a block animation, at each of its steps. */
    void blockAnimation(int routine, BlockAnimation animation);

    /** A start or respawn routine of the level. */
    void start(int routine);
}
