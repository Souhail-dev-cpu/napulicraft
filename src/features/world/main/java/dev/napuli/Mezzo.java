package dev.napuli;

/** Something hired in the city that is drawn as a free-form model: boats, bicycles, scooters. */
public interface Mezzo {
    String mesh();
    String look();
    /** how far the wheels or the paddles have turned, in radians, and how much the bars are turned */
    default float turned(float part) { return 0; }
    default float steering(float part) { return 0; }
    /** nose up, sideways, lift: how it lies on the ground or on the sea */
    default float[] lies(float part) { return new float[3]; }
}
