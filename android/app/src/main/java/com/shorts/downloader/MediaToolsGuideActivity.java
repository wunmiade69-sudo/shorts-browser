package com.shorts.downloader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Help content lives on a separate screen so editing controls stay compact. */
public final class MediaToolsGuideActivity extends EdgeToEdgeActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);
        LinearLayout content = StudioUi.root(this);
        StudioUi.add(content, StudioUi.compactHeader(this, "Media tools guide", this::finish, this::finish), this, 15);
        StudioUi.add(content, StudioUi.paragraph(this,
                "Choose a topic to see the steps. Editing controls stay in the editor so the preview keeps most of the screen."), this, 12);

        addGuide(content, R.drawable.ic_media_photo, "Photo Studio", new String[]{
                "Choose a photo. The image preview stays at the top while you edit.",
                "Use the tool grid to open Transform, Crop, Looks, Adjust, Frame or Text. Only one tool panel is shown at a time.",
                "Undo and Redo restore previous edit settings. Save a copy keeps the original file unchanged.",
                "Large photos are sampled for preview on low-memory phones; export may take longer for very large files."
        });
        addGuide(content, R.drawable.ic_media_video, "Video Studio", new String[]{
                "Choose a video and wait until the preview says it is ready. Tap Preview to play or pause.",
                "Scrub the timeline and use Set start and Set end to choose a range. Cut & join can keep segments or remove a selected middle range.",
                "The Audio panel chooses your soundtrack. Effects & tracks adds more audio layers; mute the original audio if you do not want it mixed in.",
                "MP4 export re-renders your edit, including effects, captions, transitions and output sizing. Keep free storage available. Preview speed only changes playback in the preview.",
                "Export shows progress and can be cancelled. When it finishes, use Open saved video or Share video. A failed or cancelled export removes its partial destination when the file provider allows it."
        });
        addGuide(content, R.drawable.ic_media_archive, "ZIP & APK tools", new String[]{
                "Inspect a ZIP before extracting it, then choose the destination folder.",
                "APK installation is started by you and Android may show its own confirmation screen.",
                "Only open archives and APK files you trust."
        });
        addGuide(content, R.drawable.ic_tool_effects, "Preview troubleshooting", new String[]{
                "If a video frame is not visible, wait for loading to finish, tap Play preview, then try choosing the file again.",
                "Some unusual codecs are not supported by the phone's media decoder. Try a standard MP4 encoded with H.264 video and AAC audio.",
                "Keep enough free storage for the exported copy and leave the app open during export."
        });
        ScrollView scroll = StudioUi.scroll(this, content);
        setContentView(scroll);
    }

    private void addGuide(LinearLayout parent, int icon, String title, String[] lines) {
        LinearLayout card = StudioUi.card(this);
        LinearLayout header = StudioUi.row(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(StudioUi.iconImage(this, icon, title),
                new LinearLayout.LayoutParams(StudioUi.dp(this, 27), StudioUi.dp(this, 27)));
        TextView name = StudioUi.text(this, title, 16, StudioUi.TEXT, true);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, -2, 1f);
        nameParams.leftMargin = StudioUi.dp(this, 11);
        header.addView(name, nameParams);
        TextView chevron = StudioUi.text(this, "⌄", 20, StudioUi.GOLD, true);
        header.addView(chevron);
        card.addView(header);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setVisibility(View.GONE);
        for (int i = 0; i < lines.length; i++) {
            TextView line = StudioUi.paragraph(this, (i + 1) + ".  " + lines[i]);
            line.setPadding(0, StudioUi.dp(this, 8), 0, StudioUi.dp(this, 5));
            details.addView(line);
        }
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(-1, -2);
        detailsParams.topMargin = StudioUi.dp(this, 6);
        card.addView(details, detailsParams);
        card.setFocusable(true);
        card.setClickable(true);
        card.setOnClickListener(v -> {
            boolean expanded = details.getVisibility() != View.VISIBLE;
            details.setVisibility(expanded ? View.VISIBLE : View.GONE);
            chevron.setText(expanded ? "⌃" : "⌄");
        });
        StudioUi.add(parent, card, this, 10);
    }
}
