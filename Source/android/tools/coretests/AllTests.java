public final class AllTests {
    public static void main(String[] a) throws Exception {
        if (a.length > 0 && a[0].equals("dumpLens")) { TimewarpTest.dumpLens(System.out); return; }
        if (a.length > 0 && a[0].equals("discoverLive")) { System.exit(DiscoveryTest.live()); }
        if (a.length > 0 && a[0].equals("dumpShader")) { TimewarpTest.dumpShader(System.out, 160, 80); return; }
        CamGeomTest.run();
        HandGesturesTest.run();
        TimewarpTest.run();
        HmdLinkTest.run(System.getenv("STORM_INFO_BIN"));
        VoiceCommandsTest.run();
        ExtrasTest.run();
        DiscoveryTest.run();
        ImuFusionTest.run();
        System.exit(T.finish());
    }
}
