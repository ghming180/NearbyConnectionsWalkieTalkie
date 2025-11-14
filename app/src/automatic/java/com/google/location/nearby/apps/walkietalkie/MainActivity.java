package com.google.location.nearby.apps.walkietalkie;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.ImageView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.gms.nearby.connection.Payload;
import com.google.android.gms.nearby.connection.PayloadTransferUpdate;
import com.google.android.gms.nearby.connection.Strategy;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simplified Walkie-Talkie demo that can send and receive photos via Nearby Connections.
 */
public class MainActivity extends ConnectionsActivity {

    private final java.util.Map<Long, File> mIncomingTempFiles = new ConcurrentHashMap<>();
    private final java.util.Map<Long, PhotoMeta> mIncomingMetas = new ConcurrentHashMap<>();
    private final java.util.Map<Long, PhotoMeta> mOutgoingMetas = new ConcurrentHashMap<>();
    private final Set<String> mConnectedIds = new HashSet<>();
    private ActivityResultLauncher<Intent> mPickImageLauncher;
    private ImageView mImgReceived;

    /** Metadata wrapper for transferred photos. */
    static class PhotoMeta {
        long payloadId;
        String displayName;
        String mimeType;
        long size;

        String toWire() {
            return "PHOTO_META|" + payloadId + "|" + displayName + "|" + mimeType + "|" + size;
        }

        static PhotoMeta fromWire(String s) {
            if (s == null || !s.startsWith("PHOTO_META|")) return null;
            String[] p = s.split("\\|");
            if (p.length < 5) return null;
            PhotoMeta m = new PhotoMeta();
            m.payloadId = Long.parseLong(p[1]);
            m.displayName = p[2];
            m.mimeType = p[3];
            m.size = Long.parseLong(p[4]);
            return m;
        }
    }
    @Override
    public String getServiceId() {
        return "com.google.location.nearby.apps.walkietalkie.automatic.SERVICE_ID";
    }

    @Override
    protected String getName() {
        return android.os.Build.MODEL + "_" + System.currentTimeMillis() % 10000;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mImgReceived = findViewById(R.id.img_received);
        Button shareBtn = findViewById(R.id.btn_share);
        if (shareBtn != null) {
            shareBtn.setOnClickListener(v -> openPhotoPicker());
        }

        mPickImageLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) sendPhotoViaNearby(uri);
                    }
                });
    }

    /** Required by ConnectionsActivity. */
    @Override
    public Strategy getStrategy() {
        return Strategy.P2P_CLUSTER;
    }

    /** Required permissions for Nearby + photo sharing. */
    @Override
    protected String[] getRequiredPermissions() {
        return join(super.getRequiredPermissions(), Manifest.permission.RECORD_AUDIO);
    }

    /** Joins two string arrays together. */
    private static String[] join(String[] a, String... b) {
        String[] joined = new String[a.length + b.length];
        System.arraycopy(a, 0, joined, 0, a.length);
        System.arraycopy(b, 0, joined, a.length, b.length);
        return joined;
    }


    // ------------------- Photo sending & receiving -------------------

    private void openPhotoPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        mPickImageLauncher.launch(intent);
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        }
        return null;
    }

    private long querySize(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getLong(0);
        }
        return -1L;
    }

    private String queryMime(Uri uri) {
        String m = getContentResolver().getType(uri);
        if (m == null) {
            String name = queryDisplayName(uri);
            if (name != null) {
                String ext = MimeTypeMap.getFileExtensionFromUrl(name);
                if (ext != null)
                    m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            }
        }
        return m;
    }

    /** Send selected photo to all connected peers. */
    private void sendPhotoViaNearby(@NonNull Uri uri) {
        if (mConnectedIds.isEmpty()) {
            toast("No connected peer.");
            return;
        }
        try {
            String name = queryDisplayName(uri);
            String mime = queryMime(uri);
            long size = querySize(uri);

            ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(uri, "r");
            if (pfd == null) {
                toast("Open file failed");
                return;
            }
            Payload filePayload = Payload.fromFile(pfd);
            long pid = filePayload.getId();

            PhotoMeta meta = new PhotoMeta();
            meta.payloadId = pid;
            meta.displayName = name == null ? "photo_" + pid + ".jpg" : name;
            meta.mimeType = mime == null ? "image/*" : mime;
            meta.size = size;

            mOutgoingMetas.put(pid, meta);
            Payload metaBytes = Payload.fromBytes(meta.toWire().getBytes(StandardCharsets.UTF_8));
            send(metaBytes);
            send(filePayload);

            toast("Sharing photo...");
        } catch (Exception e) {
            e.printStackTrace();
            toast("Share failed: " + e.getMessage());
        }
    }

    @Override
    protected void onReceive(Endpoint endpoint, Payload payload) {
        if (payload.getType() == Payload.Type.BYTES) {
            byte[] b = payload.asBytes();
            if (b != null) {
                PhotoMeta meta = PhotoMeta.fromWire(new String(b, StandardCharsets.UTF_8));
                if (meta != null) mIncomingMetas.put(meta.payloadId, meta);
            }
        } else if (payload.getType() == Payload.Type.FILE) {
            Payload.File pf = payload.asFile();
            if (pf != null) mIncomingTempFiles.put(payload.getId(), pf.asJavaFile());
        }
    }

    @Override
    protected void onTransferUpdate(Endpoint endpoint, PayloadTransferUpdate update) {
        if (update.getStatus() == PayloadTransferUpdate.Status.SUCCESS) {
            tryBindAndDisplayIfReady(update.getPayloadId());
        }
    }

    private void tryBindAndDisplayIfReady(long pid) {
        PhotoMeta meta = mIncomingMetas.get(pid);
        File tmp = mIncomingTempFiles.get(pid);
        if (meta == null || tmp == null || !tmp.exists()) return;
        File dst = new File(getCacheDir(), meta.displayName);
        try (InputStream in = new FileInputStream(tmp);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
        } catch (IOException e) {
            e.printStackTrace();
        }
        runOnUiThread(() -> displayImage(dst));
        toast("Photo received: " + meta.displayName);
        mIncomingMetas.remove(pid);
        mIncomingTempFiles.remove(pid);
    }

    private void displayImage(File file) {
        Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath());
        mImgReceived.setImageBitmap(bmp);
    }

    private void toast(String s) {
        runOnUiThread(() ->
                android.widget.Toast.makeText(this, s,
                        android.widget.Toast.LENGTH_SHORT).show());
    }
}
