package ke.kigo.rill;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/**
 * Liquid glass: a container that lenses whatever sits behind it. Near the rim the backdrop bends
 * in from outside the shape and splits slightly into colour, as light does through a thick,
 * rounded pane, while the middle stays clear. Children sit on top of the glass.
 */
final class Glass extends FrameLayout {
    /** What the glass sees through, drawn in the coordinates of {@link #space()}. */
    interface Backdrop {
        View space();
        void draw(Canvas canvas);
    }

    private static final String LENS = """
            uniform shader content;
            uniform float2 size;
            uniform float2 origin;
            uniform float radius;
            uniform float bezel;
            uniform float strength;
            uniform float dim;
            uniform float frost;
            uniform float haze;

            // A few nearby samples averaged: a light frost done inside the lens, so there's no
            // separate blur layer whose position a phone's GPU could shift.
            half3 soft(float2 at) {
                // Frosted enough that words behind can't be read through words in front: samples
                // spread evenly over a disc.
                if (haze > 0.0) {
                    float3 far = float3(0.0);
                    for (int i = 0; i < 20; i++) {
                        float turn = float(i) * 2.39996;
                        far += float3(content.eval(at + haze * sqrt((float(i) + 0.5) / 20.0) * float2(cos(turn), sin(turn))).rgb);
                    }
                    return half3(far / 20.0);
                }
                half3 sum = content.eval(at).rgb * 0.4;
                sum += content.eval(at + float2(frost, 0.0)).rgb * 0.15;
                sum += content.eval(at - float2(frost, 0.0)).rgb * 0.15;
                sum += content.eval(at + float2(0.0, frost)).rgb * 0.15;
                sum += content.eval(at - float2(0.0, frost)).rgb * 0.15;
                return sum;
            }

            float box(float2 p, float2 b, float r) {
                float2 q = abs(p) - b + r;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            half4 main(float2 coord) {
                float2 halfSize = size * 0.5;
                float2 p = coord - origin - halfSize;
                float d = box(p, halfSize, radius);
                // The shader cuts its own rounded shape, with a one-pixel soft edge. Phones render
                // effects in their own layer and may ignore a clip, so nothing outside may show.
                float coverage = clamp(0.5 - d, 0.0, 1.0);
                if (coverage <= 0.0) {
                    return half4(0.0);
                }
                float edge = clamp(1.0 + d / bezel, 0.0, 1.0);
                float bend = edge * edge * edge * strength;
                float2 n = float2(box(p + float2(1.0, 0.0), halfSize, radius) - box(p - float2(1.0, 0.0), halfSize, radius),
                                  box(p + float2(0.0, 1.0), halfSize, radius) - box(p - float2(0.0, 1.0), halfSize, radius));
                n = n / max(length(n), 0.0001);
                float2 centre = origin + halfSize;
                float2 at = centre + (coord - centre) * 0.985 + n * bend;
                float spread = bend * 0.14;
                half3 base = soft(at);
                half red = content.eval(at + n * spread).r;
                half blue = content.eval(at - n * spread).b;
                // The split would show the words behind sharply again through a haze.
                half split = haze > 0.0 ? 0.0 : 0.6;
                half4 colour = half4(mix(base.r, red, split), base.g, mix(base.b, blue, split), 1.0);
                // A touch more colour, as light through thick glass looks richer.
                half luma = dot(colour.rgb, half3(0.2126, 0.7152, 0.0722));
                colour.rgb = mix(half3(luma), colour.rgb, 1.3);
                // Dim the clear middle so controls on the glass stay legible; the rim keeps its light.
                colour.rgb *= half(mix(dim, 1.0, edge));
                float rim = edge * edge * edge * edge;
                float key = max(dot(n, float2(-0.7071, -0.7071)), 0.0);
                float fill = max(dot(n, float2(0.7071, 0.7071)), 0.0);
                colour.rgb += half3(rim * (0.30 * key + 0.12 * fill));
                colour.a = 1.0;
                return colour * half(coverage);
            }
            """;

    private final Backdrop backdrop;
    private final float radius;
    private final float blur;
    private final float bezel;
    private final float strength;
    private float dim = 1f, haze;
    private int margin;
    private final GlassDrawable surface;
    private final Path shape = new Path();
    private final int[] here = new int[2];
    private final int[] there = new int[2];
    private RenderNode node;

    /** @param radius corner radius in px, or below zero for a pill */
    Glass(Context context, Backdrop backdrop, int tint, float radius, float blur, float bezel, float strength) {
        super(context);
        this.backdrop = backdrop;
        this.radius = radius;
        this.blur = blur;
        this.bezel = bezel;
        this.strength = strength;
        float density = context.getResources().getDisplayMetrics().density;
        margin = (int) Math.ceil(strength * 1.6f + blur * 2f + 4 * density);
        surface = new GlassDrawable(tint, radius, Math.max(1f, density * 0.9f));
        setWillNotDraw(false);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), corner());
            }
        });
    }

    /** How dark the middle of the glass is, from 0 (black) to 1 (clear). */
    Glass dim(float value) {
        dim = value;
        return this;
    }

    /** Blurs what's behind over this many px, for glass that has words on it. */
    Glass haze(float value) {
        haze = value;
        margin += (int) Math.ceil(value);
        return this;
    }

    private float corner() {
        return radius < 0 ? getHeight() / 2f : radius;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        shape.reset();
        shape.addRoundRect(0, 0, w, h, corner(), corner(), Path.Direction.CW);
        surface.setBounds(0, 0, w, h);
        if (backdrop == null || w == 0 || h == 0) return;
        RuntimeShader lens = new RuntimeShader(LENS);
        lens.setFloatUniform("size", w, h);
        lens.setFloatUniform("origin", margin, margin);
        lens.setFloatUniform("radius", corner());
        lens.setFloatUniform("bezel", Math.min(bezel, Math.min(w, h) / 2f));
        lens.setFloatUniform("strength", strength);
        lens.setFloatUniform("dim", dim);
        lens.setFloatUniform("frost", Math.max(0.5f, blur));
        lens.setFloatUniform("haze", haze);
        // One effect, no chain: chained effects let some GPUs offset the lens input by a few pixels.
        RenderEffect effect = RenderEffect.createRuntimeShaderEffect(lens, "content");
        node = new RenderNode("glass");
        node.setRenderEffect(effect);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (node != null && canvas.isHardwareAccelerated()) {
            View space = backdrop.space();
            getLocationInWindow(here);
            space.getLocationInWindow(there);
            int w = getWidth() + 2 * margin, h = getHeight() + 2 * margin;
            node.setPosition(0, 0, w, h);
            RecordingCanvas recording = node.beginRecording(w, h);
            recording.drawColor(Palette.of(getContext()).bg());
            recording.translate(margin - (here[0] - there[0]), margin - (here[1] - there[1]));
            backdrop.draw(recording);
            node.endRecording();
            canvas.save();
            canvas.translate(-margin, -margin);
            canvas.drawRenderNode(node);
            canvas.restore();
        }
        surface.draw(canvas);
    }
}
