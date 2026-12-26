package bfvdesktop2.device;

/**
 * Works out climb rate from altitude readings. This is the same filter as in
 * the vario's firmware (kalman_update in bluefly.c) and the first BFVDesktop.
 */
final class KalmanFilter {

    private static final double ACCELERATION_VARIANCE = 1.0; // as in the firmware
    private static final double UNKNOWN = 1e10;

    private double altitude;
    private double climb;

    // how unsure it is of each, and of the two together
    private double varAltitude = UNKNOWN;
    private double covariance;
    private double varClimb;

    /**
     * @param measured metres
     * @param noise    variance of the measurement: the vario's positionNoise setting
     * @param dt       seconds since the last measurement
     */
    void update(double measured, double noise, double dt) {
        // where it should be by now
        altitude += climb * dt;
        varAltitude += 2 * dt * covariance + dt * dt * varClimb + ACCELERATION_VARIANCE * dt * dt * dt * dt / 4;
        covariance += dt * varClimb + ACCELERATION_VARIANCE * dt * dt * dt / 2;
        varClimb += ACCELERATION_VARIANCE * dt * dt;

        // correct that with the measurement
        double off = measured - altitude;
        double altitudeGain = varAltitude / (varAltitude + noise);
        double climbGain = covariance / (varAltitude + noise);
        altitude += altitudeGain * off;
        climb += climbGain * off;
        varClimb -= covariance * climbGain;
        covariance -= covariance * altitudeGain;
        varAltitude -= varAltitude * altitudeGain;
    }

    /** Metres per second. */
    double climb() {
        return climb;
    }
}
