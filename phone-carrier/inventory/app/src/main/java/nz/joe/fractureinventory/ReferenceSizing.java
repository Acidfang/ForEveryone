package nz.joe.fractureinventory;

public final class ReferenceSizing {
    private ReferenceSizing() {}
    public static double estimateMm(double knownMm,double referencePixels,double partPixels) {
        if(!Double.isFinite(knownMm)||!Double.isFinite(referencePixels)||!Double.isFinite(partPixels)||knownMm<=0||referencePixels<=0||partPixels<=0)throw new IllegalArgumentException("Reference length and both pixel spans must be positive and finite.");
        double value=knownMm*(partPixels/referencePixels);
        if(!Double.isFinite(value)||value<=0)throw new IllegalArgumentException("Size calculation is outside its supported range.");
        return value;
    }
}
