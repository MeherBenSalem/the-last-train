package com.thelasttrain.audio;

/** First-order 300 Hz high pass and two 3.6 kHz low passes at Simple Voice Chat's 48 kHz. */
public final class RadioFilter {
    private float previous,high,low,second;

    public short[] apply(short[] in) {
        short[] out=new short[in.length];
        for (int i=0;i<in.length;i++) {
            high=.962f*(high+in[i]-previous);
            previous=in[i];
            low+=.376f*(high-low);
            second+=.376f*(low-second);
            out[i]=(short)(26400*Math.tanh(second/20800));
        }
        return out;
    }
}
