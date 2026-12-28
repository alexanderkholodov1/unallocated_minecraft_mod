package org.unallocated.client.route;

/**
 * What the arrow has to say besides a direction, because it is flat and the world is not.
 * @param key ending of the language key for the metres; @param climb blocks up or down to count too; @param turns whether a direction still means something
 */
record ArrowHeight(String key, int climb, boolean turns) {
    /** Steeper than any gallery or path is a ladder, a floor or a roof. @param flat blocks over the ground to the next point; @param up how much higher than the feet it is; @param rest blocks left from there */
    static ArrowHeight of(double flat, double up, int rest) {
        if (Math.abs(up) >= 2 && Math.abs(up) > flat) return new ArrowHeight(up > 0 ? ".above" : ".below", (int) Math.round(Math.abs(up)), flat >= 1);
        return rest == 0 && flat < 1.2 ? new ArrowHeight(".here", 0, false) : new ArrowHeight("", 0, true);
    }
}
