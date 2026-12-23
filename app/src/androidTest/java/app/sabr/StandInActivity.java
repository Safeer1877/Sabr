package app.sabr;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Another app, for the guard to look at. Java, because the test package carries no Kotlin library of its own. */
public final class StandInActivity extends Activity {
    public static final String SCENE = "scene";
    public static final String ADDRESS = "address";
    public static final String SHORT_VIDEO = "short-video";
    public static final String SHORT_VIDEO_TAB = "short-video-tab";
    public static final String BROWSER = "browser";
    public static final String PICTURES = "pictures";
    private static final int STRIPE = 4;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, getResources().getDisplayMetrics().heightPixels / 10, 0, 0);
        String scene = String.valueOf(getIntent().getStringExtra(SCENE));
        content.addView(label("Stand-in app"));
        if (scene.equals(SHORT_VIDEO)) {
            TextView player = label("Endless video");
            player.setId(app.sabr.test.R.id.stand_in_short_video);
            content.addView(player);
        } else if (scene.equals(SHORT_VIDEO_TAB)) {
            TextView tab = label("Endless video");
            tab.setContentDescription("Clips, tab 3 of 5");
            tab.setSelected(true);
            content.addView(tab);
        } else if (scene.equals(BROWSER)) {
            TextView bar = label(getIntent().getStringExtra(ADDRESS));
            bar.setId(app.sabr.test.R.id.stand_in_address);
            content.addView(bar);
        } else if (scene.equals(PICTURES)) {
            // Both must fit on any screen, or the harmless one would be missing instead of uncovered.
            int side = getResources().getDisplayMetrics().heightPixels / 4;
            content.addView(picture(Color.RED, side), new LinearLayout.LayoutParams(side, side));
            content.addView(picture(Color.GREEN, side), new LinearLayout.LayoutParams(side, side));
        }
        setContentView(content);
    }

    private TextView label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(24);
        return view;
    }

    /** Fine stripes: they are sharp while visible and melt into one colour once covered. */
    private ImageView picture(int color, int side) {
        Bitmap bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        for (int x = 0; x < side; x++) {
            for (int y = 0; y < side; y++) {
                bitmap.setPixel(x, y, (x / STRIPE) % 2 == 0 ? color : Color.BLACK);
            }
        }
        ImageView view = new ImageView(this);
        view.setImageBitmap(bitmap);
        return view;
    }
}
