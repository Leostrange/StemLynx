package io.leostrange.uvr;

/** Sizing uses the anchor's actual measured width and the usable screen bounds. */
final class MenuGeometry {
    static int limitHeight(int cap,int below,int above,int fallback){
        int available=Math.max(below,above);
        return Math.max(1,Math.min(cap,available>0?available:fallback));
    }
    static int popupHeight(int measured,int limit){return Math.max(1,Math.min(measured,limit));}
    static int anchoredOffset(int below,int height,int gap,int anchorHeight){return below>=height?gap:-anchorHeight-height-gap;}
    static int offset(int below,int height,int gap){return below>=height?gap:-gap;}
}
