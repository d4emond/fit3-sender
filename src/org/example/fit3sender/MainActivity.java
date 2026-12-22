package org.example.fit3sender;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Sends text to a watch by posting it as a series of phone notifications. */
public class MainActivity extends Activity {
    private static final String CHANNEL = "watch";
    private static final int PICK_FILE = 1;
    private static final int PICK_PICTURE = 2;
    // Fit3 screen size in pixels.
    private static final int SCREEN_WIDTH = 256;
    private static final int SCREEN_HEIGHT = 402;
    private static final int MAX_CHARS = 20000;
    private static final int DEFAULT_PART = 150;
    private static final long DELAY_MS = 1500;
    // Static so that queued parts survive the activity being closed.
    private static final Handler QUEUE = new Handler(Looper.getMainLooper());
    private static int nextId = 1;

    private EditText text;
    private EditText partSize;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        text = new EditText(this);
        text.setId(View.generateViewId());
        text.setHint("Type or paste text");
        text.setMinLines(6);
        layout.addView(text);

        TextView label = new TextView(this);
        label.setText("Characters per notification");
        layout.addView(label);

        partSize = new EditText(this);
        partSize.setInputType(InputType.TYPE_CLASS_NUMBER);
        partSize.setText(String.valueOf(DEFAULT_PART));
        layout.addView(partSize);

        addButton(layout, "Open text file", v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("text/*");
            startActivityForResult(pick, PICK_FILE);
        });
        addButton(layout, "Send picture", v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            startActivityForResult(pick, PICK_PICTURE);
        });
        addButton(layout, "Send to watch", v -> send(text.getText().toString()));
        addButton(layout, "Send length test", v -> send(ruler()));
        addButton(layout, "Stop sending", v -> QUEUE.removeCallbacksAndMessages(null));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);

        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Text for watch", NotificationManager.IMPORTANCE_DEFAULT));
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
        }

        if (state == null) {
            readShared(getIntent());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        readShared(intent);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == PICK_FILE && result == RESULT_OK && data != null) {
            load(data.getData());
        } else if (request == PICK_PICTURE && result == RESULT_OK && data != null) {
            sendPicture(data.getData());
        }
    }

    /** Saves a screen-sized copy for the Photos watch face, and tries it as a notification. */
    private void sendPicture(Uri uri) {
        try {
            Bitmap source = ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(getContentResolver(), uri),
                    (decoder, info, src) -> {
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int width = info.getSize().getWidth();
                        int height = info.getSize().getHeight();
                        float scale = Math.min(1f, 1024f / Math.max(width, height));
                        decoder.setTargetSize(Math.max(1, (int) (width * scale)),
                                Math.max(1, (int) (height * scale)));
                    });

            // The whole picture, centred on black.
            Bitmap screen = Bitmap.createBitmap(SCREEN_WIDTH, SCREEN_HEIGHT, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(screen);
            canvas.drawColor(Color.BLACK);
            float scale = Math.min((float) SCREEN_WIDTH / source.getWidth(),
                    (float) SCREEN_HEIGHT / source.getHeight());
            int width = Math.round(source.getWidth() * scale);
            int height = Math.round(source.getHeight() * scale);
            int left = (SCREEN_WIDTH - width) / 2;
            int top = (SCREEN_HEIGHT - height) / 2;
            canvas.drawBitmap(source, null, new Rect(left, top, left + width, top + height),
                    new Paint(Paint.FILTER_BITMAP_FLAG));

            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,
                    "fit3-" + System.currentTimeMillis() + ".png");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Fit3");
            Uri saved = getContentResolver()
                    .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            try (OutputStream out = getContentResolver().openOutputStream(saved)) {
                screen.compress(Bitmap.CompressFormat.PNG, 100, out);
            }

            Notification notification = new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_email)
                    .setContentTitle("Picture")
                    .setContentText("Saved to Pictures/Fit3")
                    .setLargeIcon(screen)
                    .setStyle(new Notification.BigPictureStyle().bigPicture(screen))
                    .build();
            getSystemService(NotificationManager.class)
                    .notify((int) System.currentTimeMillis(), notification);
            toast("Saved to Pictures/Fit3. For the watch face: Galaxy Wearable, Watch faces, "
                    + "Photos, Customise, Background, Gallery");
        } catch (Exception e) {
            toast("Could not use the picture: " + e.getMessage());
        }
    }

    private void addButton(LinearLayout layout, String name, View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(name);
        button.setOnClickListener(action);
        layout.addView(button);
    }

    /** Fills the text box from another app's Share menu. */
    private void readShared(Intent intent) {
        if (!Intent.ACTION_SEND.equals(intent.getAction())) {
            return;
        }
        CharSequence shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        Uri file = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (file != null && intent.getType() != null && intent.getType().startsWith("image/")) {
            sendPicture(file);
        } else if (shared != null) {
            text.setText(shared);
        } else if (file != null) {
            load(file);
        }
    }

    private void load(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri);
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            StringBuilder out = new StringBuilder();
            char[] buffer = new char[4096];
            int read;
            while (out.length() <= MAX_CHARS && (read = reader.read(buffer)) != -1) {
                out.append(buffer, 0, read);
            }
            if (out.length() > MAX_CHARS) {
                out.setLength(MAX_CHARS);
                toast("File cut to " + MAX_CHARS + " characters");
            }
            text.setText(out);
        } catch (Exception e) {
            toast("Could not read the file: " + e.getMessage());
        }
    }

    private void send(String message) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled()) {
            toast("Allow notifications for this app first");
            return;
        }
        int size;
        try {
            size = Integer.parseInt(partSize.getText().toString().trim());
        } catch (NumberFormatException e) {
            size = DEFAULT_PART;
        }
        List<String> parts = split(message, Math.max(20, Math.min(size, 1000)));
        if (parts.isEmpty()) {
            toast("Nothing to send");
            return;
        }
        QUEUE.removeCallbacksAndMessages(null);
        Context app = getApplicationContext();
        // Last part goes first, so part 1 ends up newest, at the top of the watch's list.
        for (int i = parts.size() - 1; i >= 0; i--) {
            String title = (i + 1) + "/" + parts.size();
            String body = parts.get(i);
            QUEUE.postDelayed(() -> post(app, title, body), (parts.size() - 1 - i) * DELAY_MS);
        }
        toast("Sending " + parts.size() + " notification(s)");
    }

    private static void post(Context context, String title, String body) {
        int id = nextId++;
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                // A group of its own, so Android does not bundle the parts together.
                .setGroup("part" + id)
                .build();
        context.getSystemService(NotificationManager.class)
                .notify((int) System.currentTimeMillis() + id, notification);
    }

    /** Splits at spaces where possible, never inside a two-char symbol such as an emoji. */
    static List<String> split(String message, int size) {
        List<String> parts = new ArrayList<>();
        String rest = message.trim();
        while (rest.length() > size) {
            int cut = size;
            while (cut > size / 2 && !Character.isWhitespace(rest.charAt(cut))) {
                cut--;
            }
            if (!Character.isWhitespace(rest.charAt(cut))) {
                cut = size;
                if (Character.isHighSurrogate(rest.charAt(cut - 1))) {
                    cut--;
                }
            }
            parts.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        if (!rest.isEmpty()) {
            parts.add(rest);
        }
        return parts;
    }

    /** Numbered markers: the last one visible on the watch shows how much text fits. */
    private static String ruler() {
        StringBuilder out = new StringBuilder();
        for (int i = 10; i <= 500; i += 10) {
            String mark = "[" + i + "]";
            while (out.length() < i - mark.length()) {
                out.append('.');
            }
            out.append(mark);
        }
        return out.toString();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
