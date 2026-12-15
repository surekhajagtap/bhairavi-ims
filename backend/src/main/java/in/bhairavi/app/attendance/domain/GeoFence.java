package in.bhairavi.app.attendance.domain;

/**
 * The office circle (ATT-01, 02; TRD 6.4): inside if the distance to the office is at most the radius plus the
 * phone's reported accuracy, counting at most 50 m of accuracy.
 */
public record GeoFence(double lat, double lng, int radiusM) {

    static final double EARTH_RADIUS_M = 6_371_000;
    static final double MAX_ACCURACY_ALLOWANCE_M = 50;

    /** Result of a check: the distance and how far outside the circle (0 when inside the radius). */
    public record Check(boolean inside, double distanceM, double outsideByM) {
    }

    public Check check(double atLat, double atLng, Double accuracyM) {
        double d = distanceM(lat, lng, atLat, atLng);
        double allowance = accuracyM == null || accuracyM < 0 ? 0 : Math.min(accuracyM, MAX_ACCURACY_ALLOWANCE_M);
        return new Check(d <= radiusM + allowance, d, Math.max(0, d - radiusM));
    }

    /** Great-circle distance (haversine) in metres. */
    public static double distanceM(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = Math.toRadians(lat2 - lat1);
        double dl = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
