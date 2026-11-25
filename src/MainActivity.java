package mx.salatv.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import android.view.SurfaceView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.datasource.DefaultHttpDataSource;

public class MainActivity extends Activity {
    private static final int BG = 0xff101722;
    private static final int PANEL = 0xff202e40;
    private static final int ACCENT = 0xff9ce9d1;
    private static final int MUTED = 0xffb5c6d9;
    private static final String KEY = "sala-tv-profile";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final ExecutorService artwork = Executors.newFixedThreadPool(3);
    private final android.util.LruCache<String, android.graphics.Bitmap> posters =
            new android.util.LruCache<String, android.graphics.Bitmap>(18000) {
                @Override protected int sizeOf(String key, android.graphics.Bitmap image) {
                    return Math.max(1, image.getByteCount() / 1024);
                }
            };
    private SharedPreferences settings;
    private SharedPreferences progress;
    private Provider provider;
    private String userProfile;
    private LinearLayout content;
    private ScrollView scroller;
    private Runnable back = () -> {};
    private int screen;
    private VideoView video;
    private Item playing;
    private Runnable playbackBack;
    private TextView positionLabel;
    private Button playPause;
    private boolean prepared;
    private boolean resumeOnReturn;
    private int position;
    private LinearLayout liveHeader, liveSidebar, liveRight;
    private LinearLayout liveCategories;
    private FrameLayout livePreview;
    private LinearLayout liveActions;
    private final LinkedHashMap<String, Item> multiSelection = new LinkedHashMap<>();
    private final List<ExoPlayer> multiPlayers = new ArrayList<>();
    private final List<FrameLayout> multiTiles = new ArrayList<>();
    private int multiAudio;
    private TextView liveStatus, liveTitle;
    private Button expandLiveButton;
    private LinearLayout liveControlRow;
    private List<Item> tuningOrder = Collections.emptyList();
    private final Runnable hideLiveOverlay = () -> {
        if (this.liveFull && liveActions != null) {
            livePreview.requestFocus();
            liveActions.setVisibility(View.GONE);
        }
    };
    private View liveFocusedChannel;
    private FrameLayout liveStage, liveInline;
    private Button playerShortcut;
    private Button mosaicShortcut;
    private View pressedChannel;
    private boolean mosaicLongPressHandled;
    private final Runnable markMosaicChannel = () -> {
        if (pressedChannel == null || !pressedChannel.hasFocus()) return;
        mosaicLongPressHandled = true;
        toggleMosaic((Item) pressedChannel.getTag());
    };
    private boolean liveFull;
    private Runnable liveTimeout;
    private int liveRequest;
    private ExoPlayer livePlayer;
    private SurfaceView liveSurface;
    private final Runnable checkpoint = new Runnable() {
        @Override public void run() {
            if (video == null) return;
            saveProgress(false);
            updateControls();
            handler.postDelayed(this, 3000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("settings", MODE_PRIVATE);
        progress = getSharedPreferences("progress", MODE_PRIVATE);
        userProfile = settings.getString("activeProfile", "default");
        try {
            String saved = settings.getString("provider", "");
            if (!saved.isEmpty()) {
                JSONObject data = new JSONObject(unseal(saved));
                provider = new Provider(data.getString("server"), data.getString("user"), data.getString("password"));
            }
        } catch (Exception ignored) {
            provider = null;
        }
        home();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(Color.WHITE);
        view.setPadding(dp(4), dp(5), dp(4), dp(5));
        return view;
    }

    private Button button(LinearLayout parent, String text, Runnable action) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(text);
        view.setTextSize(16);
        view.setLetterSpacing(0);
        view.setSingleLine();
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        view.setPadding(dp(16), 0, dp(16), 0);
        int[][] states = {{android.R.attr.state_focused}, {}};
        view.setTextColor(new ColorStateList(states, new int[]{BG, Color.WHITE}));
        view.setBackgroundTintList(null);
        view.setStateListAnimator(null);
        android.graphics.drawable.StateListDrawable background = new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{android.R.attr.state_pressed}, panel(0xff74cdb0, 12));
        background.addState(states[0], panel(ACCENT, 12));
        GradientDrawable active = panel(0xff23443f, 12);
        active.setStroke(dp(1), 0xff519a86);
        background.addState(new int[]{android.R.attr.state_selected}, active);
        background.addState(states[1], panel(PANEL, 12));
        view.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(48));
        params.setMargins(0, dp(4), dp(8), dp(4));
        parent.addView(view, params);
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private GradientDrawable panel(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private void page(String title, Runnable previous) {
        screen++;
        back = previous;
        LinearLayout root = column();
        root.setBackgroundColor(BG);
        root.setPadding(dp(38), dp(22), dp(30), dp(18));
        TextView heading = label(title, 30);
        heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        heading.setPadding(dp(4), dp(4), dp(4), dp(14));
        if (title.equals("Rabbit IPTV")) {
            LinearLayout brand = new LinearLayout(this);
            brand.setGravity(Gravity.CENTER_VERTICAL);
            brand.setPadding(0, 0, 0, dp(7));
            ImageView mark = new ImageView(this);
            android.graphics.drawable.BitmapDrawable logo = new android.graphics.drawable.BitmapDrawable(
                    getResources(), homeBrand());
            logo.setFilterBitmap(true);
            mark.setImageDrawable(logo);
            mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
            mark.setContentDescription(title);
            brand.addView(mark, new LinearLayout.LayoutParams(dp(68), dp(50)));
            root.addView(brand);
        } else root.addView(heading);
        scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        root.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1));
        content = column();
        scroller.addView(content);
        setContentView(root);
    }

    private android.graphics.Bitmap brandOnDark;

    private android.graphics.Bitmap homeBrand() {
        if (brandOnDark != null) return brandOnDark;
        android.graphics.Bitmap source = android.graphics.BitmapFactory.decodeResource(
                getResources(), R.drawable.rabbit_home);
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = new int[width * height];
        source.getPixels(pixels, 0, width, 0, 0, width, height);
        source.recycle();
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            int lowest = Math.min(Color.red(color), Math.min(Color.green(color), Color.blue(color)));
            int opacity = Math.min(255, Math.max(0, (243 - lowest) * 3));
            if (opacity == 0) {
                pixels[i] = Color.TRANSPARENT;
                continue;
            }
            int red = removeWhite(Color.red(color), opacity);
            int green = removeWhite(Color.green(color), opacity);
            int blue = removeWhite(Color.blue(color), opacity);
            int luminance = (red * 21 + green * 72 + blue * 7) / 100;
            float contrast = Math.max(0, 85 - luminance) / 180f;
            pixels[i] = Color.argb(opacity, red + Math.round((232 - red) * contrast),
                    green + Math.round((242 - green) * contrast), blue + Math.round((255 - blue) * contrast));
        }
        brandOnDark = android.graphics.Bitmap.createBitmap(pixels, width, height, android.graphics.Bitmap.Config.ARGB_8888);
        return brandOnDark;
    }

    private static int removeWhite(int channel, int opacity) {
        return Math.max(0, 255 - (255 - channel) * 255 / opacity);
    }

    private void home() {
        page("Rabbit IPTV", this::finish);
        LinearLayout account = new LinearLayout(this);
        content.addView(account);
        Button profile = button(account, "Perfil · " + profileName(userProfile), this::profiles);
        profile.setLayoutParams(new LinearLayout.LayoutParams(dp(174), dp(42)));
        account.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        Button favorites = button(account, "Favoritos", () -> savedPage("favorites"));
        favorites.setLayoutParams(homeAction(112));
        Button planned = button(account, "Para ver", () -> savedPage("planned"));
        planned.setLayoutParams(homeAction(106));
        Button configuration = button(account, "Configuración", this::configuration);
        configuration.setLayoutParams(homeAction(144));
        LinearLayout nav = new LinearLayout(this);
        nav.setPadding(0, dp(10), 0, 0);
        content.addView(nav);
        String[] names = {"TV en vivo", "Películas", "Series"};
        for (int mode = 0; mode < names.length; mode++) {
            final int selected = mode;
            View entry = homeCard(nav, names[mode], mode, () -> {
                if (provider == null) setup();
                else categories(selected);
            });
            if (mode == 0) entry.requestFocus();
        }
        ArrayList<JSONObject> entries = new ArrayList<>();
        for (Object value : progress.getAll().values()) {
            try {
                JSONObject record = new JSONObject((String) value);
                if (provider != null && provider.id.equals(record.optString("profile"))
                        && userProfile.equals(record.optString("viewer", "default"))) entries.add(record);
            } catch (JSONException ignored) {}
        }
        entries.sort((a, b) -> Long.compare(b.optLong("updated"), a.optLong("updated")));
        LinearLayout history = homeShelf("Últimos vistos");
        if (entries.isEmpty()) homeEmpty(history, "Aquí aparecerá lo que veas.");
        for (JSONObject entry : entries.subList(0, Math.min(5, entries.size()))) {
            Item item = Item.read(entry);
            int saved = entry.optInt("position");
            String action = saved > 0 ? "Continuar desde " + time(saved)
                    : entry.optBoolean("finished") ? "Visto" : "Volver a abrir";
            homeItem(history, item, action, () -> {
                if (item.kind.equals("live")) liveGuide(item);
                else details(item, this::home);
            });
        }
        LinearLayout queue = homeShelf("Para ver");
        List<JSONObject> scheduled = orderedSaved(savedItems("planned"));
        if (scheduled.isEmpty()) homeEmpty(queue, "Tus recordatorios y títulos guardados aparecerán aquí.");
        for (JSONObject entry : scheduled) {
            Item item = Item.read(entry);
            long when = entry.optLong("when");
            String date = when == 0 ? "Guardado para después"
                    : (when <= System.currentTimeMillis() ? "Ya es hora · " : "")
                    + android.text.format.DateFormat.format("d MMM · HH:mm", when);
            homeItem(queue, item, date, () -> openSaved(item, this::home));
        }
    }

    private LinearLayout.LayoutParams homeAction(int width) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(width), dp(42));
        params.setMarginStart(dp(8));
        return params;
    }

    private LinearLayout homeShelf(String title) {
        TextView heading = label(title, 23);
        heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        heading.setPadding(0, dp(7), 0, dp(8));
        content.addView(heading);
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        content.addView(scroller);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, 0, 0, dp(14));
        scroller.addView(row);
        return row;
    }

    private void homeEmpty(LinearLayout row, String message) {
        TextView empty = label(message, 16);
        empty.setTextColor(MUTED);
        empty.setPadding(dp(18), dp(13), dp(18), dp(13));
        empty.setBackground(panel(0xff172232, 14));
        row.addView(empty);
    }

    private void homeItem(LinearLayout row, Item item, String subtitle, Runnable open) {
        boolean live = item.kind.equals("live");
        boolean series = item.kind.equals("episode") || item.kind.equals("series");
        String kind = live ? "TV en vivo" : series ? "Serie" : "Película";
        int accent = live ? 0xff9ce9d1 : series ? 0xffffbcaa : 0xffd0c2ff;
        LinearLayout card = new LinearLayout(this);
        card.setFocusable(true);
        card.setContentDescription(kind + ", " + item.title + ", " + subtitle);
        card.setOnClickListener(v -> open.run());
        card.setPadding(dp(7), dp(7), dp(9), dp(7));
        GradientDrawable focused = panel(0xff243247, 15);
        focused.setStroke(dp(2), accent);
        android.graphics.drawable.StateListDrawable surface = new android.graphics.drawable.StateListDrawable();
        surface.addState(new int[]{android.R.attr.state_focused}, focused);
        surface.addState(new int[]{}, panel(0xff192536, 15));
        card.setBackground(surface);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(275), dp(96));
        size.setMarginEnd(dp(12));
        row.addView(card, size);
        View art;
        if (item.cover.startsWith("https://")) {
            ImageView thumbnail = poster(item.cover);
            if (live) {
                thumbnail.setScaleType(ImageView.ScaleType.FIT_CENTER);
                thumbnail.setBackgroundColor(0xffecf2f4);
                thumbnail.setPadding(dp(3), dp(3), dp(3), dp(3));
            }
            art = thumbnail;
        }
        else {
            TextView mark = label(live ? "◉" : series ? "▶" : "▷", 26);
            mark.setGravity(Gravity.CENTER);
            mark.setTextColor(accent);
            mark.setBackground(panel(live ? 0xff194842 : series ? 0xff573731 : 0xff40345c, 10));
            art = mark;
        }
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(art, new LinearLayout.LayoutParams(dp(55), -1));
        LinearLayout copy = column();
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(9), 0, 0, 0);
        copy.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        card.addView(copy, new LinearLayout.LayoutParams(0, -1, 1));
        TextView tag = label(kind, 12);
        tag.setTextColor(accent);
        tag.setPadding(0, 0, 0, 0);
        copy.addView(tag);
        TextView title = label(item.title, 16);
        title.setPadding(0, dp(2), 0, dp(2));
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(title);
        TextView status = label(subtitle, 13);
        status.setPadding(0, 0, 0, 0);
        status.setTextColor(MUTED);
        status.setSingleLine();
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(status);
    }

    private String shelfKey(String shelf) {
        return shelf + "|" + userProfile + "|" + (provider == null ? "" : provider.id);
    }

    private JSONObject savedItems(String shelf) {
        try { return new JSONObject(settings.getString(shelfKey(shelf), "{}")); }
        catch (JSONException e) { return new JSONObject(); }
    }

    private String shelfId(Item item) { return item.kind + ":" + item.id; }

    private void toggleSaved(String shelf, Item item, Runnable updated) {
        JSONObject data = savedItems(shelf);
        if (data.has(shelfId(item))) {
            data.remove(shelfId(item));
            settings.edit().putString(shelfKey(shelf), data.toString()).apply();
            updated.run();
        } else if (shelf.equals("planned")) {
            new AlertDialog.Builder(this).setTitle("Guardar para ver")
                    .setItems(new String[]{"Sin horario", "Elegir fecha y hora"}, (dialog, option) -> {
                        if (option == 0) storeSaved(shelf, item, 0, updated);
                        else scheduleItem(shelf, item, updated);
                    }).show();
        } else storeSaved(shelf, item, 0, updated);
    }

    private void scheduleItem(String shelf, Item item, Runnable updated) {
        Calendar date = Calendar.getInstance();
        DatePickerDialog picker = new DatePickerDialog(this, (view, year, month, day) -> {
            date.set(year, month, day);
            new TimePickerDialog(this, (clock, hour, minute) -> {
                date.set(Calendar.HOUR_OF_DAY, hour);
                date.set(Calendar.MINUTE, minute);
                date.set(Calendar.SECOND, 0);
                date.set(Calendar.MILLISECOND, 0);
                storeSaved(shelf, item, date.getTimeInMillis(), updated);
            }, date.get(Calendar.HOUR_OF_DAY), date.get(Calendar.MINUTE), true).show();
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
        picker.getDatePicker().setMinDate(System.currentTimeMillis() - 1000);
        picker.show();
    }

    private void storeSaved(String shelf, Item item, long when, Runnable updated) {
        JSONObject data = savedItems(shelf);
        try { data.put(shelfId(item), item.write().put("when", when)); }
        catch (JSONException e) { throw new IllegalStateException(e); }
        settings.edit().putString(shelfKey(shelf), data.toString()).apply();
        updated.run();
    }

    private void savedPage(String shelf) {
        page(shelf.equals("favorites") ? "Favoritos" : "Para ver", this::home);
        JSONObject items = savedItems(shelf);
        if (items.length() == 0) content.addView(label("Todavía no hay contenido guardado.", 16));
        appendSaved(items, shelf);
        button(content, "Volver a Inicio", this::home);
    }

    private void appendSaved(JSONObject items, String shelf) {
        for (JSONObject entry : orderedSaved(items)) {
            Item item = Item.read(entry);
            long when = entry.optLong("when");
            String date = when == 0 ? "" : (when <= System.currentTimeMillis() ? "Ya es hora · " : "")
                    + android.text.format.DateFormat.format("EEE d MMM · HH:mm", when) + "  /  ";
            button(content, date + item.title, () -> openSaved(item, () -> savedPage(shelf)));
        }
    }

    private void openSaved(Item item, Runnable previous) {
        if (item.kind.equals("live")) liveGuide(item);
        else if (item.kind.equals("series")) openGuide(2, item);
        else details(item, previous);
    }

    private List<JSONObject> orderedSaved(JSONObject items) {
        ArrayList<JSONObject> entries = new ArrayList<>();
        Iterator<String> keys = items.keys();
        while (keys.hasNext()) {
            JSONObject entry = items.optJSONObject(keys.next());
            if (entry != null) entries.add(entry);
        }
        entries.sort(Comparator.comparingLong(entry -> entry.optLong("when", 0) == 0
                ? Long.MAX_VALUE : entry.optLong("when")));
        return entries;
    }

    private void shelfButtons(LinearLayout target, Item item) {
        for (String shelf : Arrays.asList("favorites", "planned")) {
            Button[] action = new Button[1];
            Runnable refresh = () -> action[0].setText(shelfLabel(shelf, item));
            action[0] = button(target, shelfLabel(shelf, item), () -> toggleSaved(shelf, item, refresh));
        }
    }

    private String shelfLabel(String shelf, Item item) {
        boolean saved = savedItems(shelf).has(shelfId(item));
        if (shelf.equals("favorites")) return saved ? "Quitar de favoritos" : "Agregar a favoritos";
        return saved ? "Quitar de Para ver" : "Guardar para ver";
    }

    private void configuration() {
        page("Configuración", this::home);
        button(content, provider == null ? "Agregar proveedor" : "Configurar proveedor", this::setup).requestFocus();
        button(content, "Perfiles de usuarios", this::profiles);
        button(content, "Volver a Inicio", this::home);
    }

    private JSONObject profilesData() {
        try { return new JSONObject(settings.getString("viewers", "{\"default\":\"Principal\"}")); }
        catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private String profileName(String id) {
        return profilesData().optString(id, "Principal");
    }

    private void profiles() {
        page("Perfiles de usuarios", this::home);
        JSONObject data = profilesData();
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            Button entry = button(content, data.optString(id) + (id.equals(userProfile) ? " · Activo" : ""), () -> {
                userProfile = id;
                settings.edit().putString("activeProfile", id).apply();
                home();
            });
            if (id.equals(userProfile)) entry.requestFocus();
        }
        button(content, "Agregar perfil", () -> editProfile(null));
        button(content, "Cambiar nombre de " + profileName(userProfile), () -> editProfile(userProfile));
        button(content, "Volver", this::home);
    }

    private void editProfile(String id) {
        page(id == null ? "Agregar perfil" : "Cambiar nombre", this::profiles);
        EditText name = field("Nombre del perfil", id == null ? "" : profileName(id), InputType.TYPE_CLASS_TEXT);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(30)});
        button(content, "Guardar perfil", () -> {
            String value = name.getText().toString().trim();
            if (value.isEmpty()) { name.setError("Escribe un nombre"); return; }
            JSONObject data = profilesData();
            String saved = id == null ? UUID.randomUUID().toString() : id;
            try { data.put(saved, value); }
            catch (JSONException e) { throw new IllegalStateException(e); }
            userProfile = saved;
            settings.edit().putString("viewers", data.toString()).putString("activeProfile", saved).apply();
            home();
        });
        button(content, "Cancelar", this::profiles);
        name.requestFocus();
    }

    private View homeCard(LinearLayout row, String title, int section, Runnable open) {
        int[] colors = {0xff15655d, 0xff4f4482, 0xff8a493c};
        int[] shade = {0xff142c32, 0xff251f3b, 0xff392625};
        FrameLayout card = new FrameLayout(this);
        card.setFocusable(true);
        card.setContentDescription(title);
        card.setOnClickListener(v -> open.run());
        GradientDrawable idle = new GradientDrawable(GradientDrawable.Orientation.BL_TR,
                new int[]{shade[section], colors[section]});
        idle.setCornerRadius(dp(20));
        GradientDrawable focused = new GradientDrawable(GradientDrawable.Orientation.BL_TR,
                new int[]{shade[section], colors[section]});
        focused.setCornerRadius(dp(20));
        focused.setStroke(dp(3), 0xffe9fff8);
        android.graphics.drawable.StateListDrawable state = new android.graphics.drawable.StateListDrawable();
        state.addState(new int[]{android.R.attr.state_focused}, focused);
        state.addState(new int[]{}, idle);
        card.setBackground(state);

        View symbol = new View(this) {
            final android.graphics.Paint pen = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas canvas) {
                canvas.save();
                canvas.scale(getWidth() / 100f, getHeight() / 100f);
                pen.setColor(0x247effdf);
                pen.setStyle(android.graphics.Paint.Style.FILL);
                canvas.drawCircle(57, 48, 45, pen);
                pen.setColor(0xffe4fff7);
                pen.setStyle(android.graphics.Paint.Style.STROKE);
                pen.setStrokeWidth(3);
                pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                if (section == 2) {
                    canvas.drawLine(39, 23, 75, 23, pen);
                    canvas.drawLine(33, 29, 81, 29, pen);
                }
                canvas.drawRoundRect(28, 36, 86, 72, 8, 8, pen);
                if (section == 0) canvas.drawLine(46, 80, 68, 80, pen);
                if (section == 1) {
                    canvas.drawLine(28, 46, 86, 46, pen);
                    canvas.drawLine(40, 36, 49, 46, pen);
                    canvas.drawLine(62, 36, 71, 46, pen);
                } else {
                    android.graphics.Path play = new android.graphics.Path();
                    play.moveTo(52, 46);
                    play.lineTo(65, 54);
                    play.lineTo(52, 62);
                    play.close();
                    canvas.drawPath(play, pen);
                }
                canvas.restore();
            }
        };
        symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams art = new FrameLayout.LayoutParams(dp(98), dp(98), Gravity.TOP | Gravity.END);
        art.setMargins(0, dp(8), dp(10), 0);
        card.addView(symbol, art);
        TextView text = label(title, 23);
        text.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams caption = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        caption.setMargins(dp(15), 0, dp(10), dp(11));
        card.addView(text, caption);
        LinearLayout.LayoutParams tile = new LinearLayout.LayoutParams(0, dp(133), 1);
        tile.setMargins(0, 0, dp(12), dp(15));
        row.addView(card, tile);
        return card;
    }

    private EditText field(String hint, String text, int type) {
        EditText field = editBox(hint, text, type);
        LinearLayout.LayoutParams spacing = new LinearLayout.LayoutParams(-1, dp(52));
        spacing.setMargins(0, 0, dp(8), dp(8));
        content.addView(field, spacing);
        return field;
    }

    private EditText editBox(String hint, String text, int type) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setText(text);
        field.setSingleLine();
        field.setInputType(type);
        field.setTextSize(17);
        field.setTextColor(Color.WHITE);
        field.setHintTextColor(MUTED);
        field.setPadding(dp(16), 0, dp(16), 0);
        GradientDrawable selected = panel(PANEL, 12);
        selected.setStroke(dp(2), ACCENT);
        android.graphics.drawable.StateListDrawable background = new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, selected);
        background.addState(new int[]{}, panel(PANEL, 12));
        field.setBackground(background);
        return field;
    }

    private void setup() {
        page("Proveedor IPTV", this::configuration);
        EditText server = field("Servidor HTTPS con puerto, si aplica",
                provider == null ? "" : provider.server, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText user = field("Usuario", provider == null ? "" : provider.user, InputType.TYPE_CLASS_TEXT);
        EditText password = field("Contraseña", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        Button[] save = new Button[1];
        TextView status = label("", 16);
        save[0] = button(content, "Probar conexión y guardar", () -> {
            Provider candidate;
            try {
                String secret = password.getText().toString();
                if (secret.isEmpty() && provider != null && provider.server.equals(server.getText().toString().trim())
                        && provider.user.equals(user.getText().toString().trim())) secret = provider.password;
                candidate = new Provider(server.getText().toString().trim(), user.getText().toString().trim(), secret);
            } catch (Exception e) {
                status.setText("Introduce una URL HTTPS válida, usuario y contraseña.");
                return;
            }
            save[0].setEnabled(false);
            status.setText("Probando conexión…");
            run(() -> {
                JSONObject response = new JSONObject(candidate.request("", "", ""));
                JSONObject account = response.optJSONObject("user_info");
                if (account == null || account.optInt("auth") != 1
                        || !"active".equalsIgnoreCase(account.optString("status", "Active"))) {
                    throw new IOException("Revisa los datos y el estado de tu cuenta con el proveedor.");
                }
                JSONObject data = new JSONObject();
                data.put("server", candidate.server).put("user", candidate.user).put("password", candidate.password);
                return seal(data.toString());
            }, encrypted -> {
                settings.edit().putString("provider", encrypted).apply();
                provider = candidate;
                configuration();
            }, message -> {
                status.setText(message);
                save[0].setEnabled(true);
                save[0].requestFocus();
            });
        });
        content.addView(status);
        button(content, "Volver", this::configuration);
        server.requestFocus();
    }

    private interface Work<T> { T execute() throws Exception; }
    private interface Result<T> { void accept(T result); }

    private <T> void run(Work<T> task, Result<T> success, Result<String> failure) {
        int ticket = screen;
        network.execute(() -> {
            try {
                T data = task.execute();
                handler.post(() -> { if (ticket == screen && !isFinishing()) success.accept(data); });
            } catch (Exception e) {
                String message = "No se pudo cargar. Revisa la conexión o consulta al proveedor.";
                if (e instanceof ProviderError) message = e.getMessage();
                if ("Revisa los datos y el estado de tu cuenta con el proveedor.".equals(e.getMessage()))
                    message = e.getMessage();
                String safe = message;
                handler.post(() -> { if (ticket == screen && !isFinishing()) failure.accept(safe); });
            }
        });
    }

    private static final String[] TITLES = {"TV en vivo", "Películas", "Series"};
    private static final String[] ACTIONS = {"live", "vod", "series"};
    private static final String[] KINDS = {"live", "movie", "series"};

    private void categories(int mode) {
        openGuide(mode, null);
    }

    private void openGuide(int mode, Item recent) {
        liveCatalog("Todos", Collections.emptyList(), this::home, mode);
        Provider source = provider;
        Button all = button(liveCategories, mode == 0 ? "Todos los canales" : "Ver todo",
                () -> loadLiveCategory(source, "", "Todos"));
        all.requestFocus();
        int initialRequest = liveCategoryRequest;
        run(() -> new JSONArray(source.request("get_" + ACTIONS[mode] + "_categories", "", "")), result -> {
            boolean startWithCategory = mode != 0 && liveCategoryRequest == initialRequest;
            for (int i = 0; i < result.length(); i++) {
                JSONObject entry = result.optJSONObject(i);
                if (entry == null) continue;
                String id = entry.optString("category_id");
                String name = entry.optString("category_name");
                if (!id.isEmpty()) {
                    Button entryButton = button(liveCategories, name, () -> loadLiveCategory(source, id, name));
                    if (startWithCategory) {
                        entryButton.requestFocus();
                        loadLiveCategory(source, id, name);
                        startWithCategory = false;
                    }
                }
            }
            if (startWithCategory) loadLiveCategory(source, "", "Todos");
        }, message -> {
            liveCategories.addView(label(message, 14));
            if (mode != 0 && liveCategoryRequest == initialRequest) loadLiveCategory(source, "", "Todos");
        });
        if (mode == 0) loadLiveCategory(source, "", "Todos");
        if (recent != null && mode == 0) {
            tunedId = recent.id;
            startLive(recent, 0);
        } else if (recent != null) {
            showGuideDetails(recent);
        }
    }

    private void liveGuide(Item recent) {
        openGuide(0, recent);
    }

    private LinearLayout liveRows;
    private EditText liveSearch;
    private TextView liveSection;
    private List<Item> liveItems = Collections.emptyList();
    private int liveCategoryRequest;
    private String tunedId = "";
    private View tunedRow;
    private View activeCategory;
    private int guideMode;
    private LinearLayout guideDetails;

    private void loadLiveCategory(Provider source, String id, String name) {
        int request = ++liveCategoryRequest;
        if (activeCategory != null) activeCategory.setSelected(false);
        View focus = getCurrentFocus();
        if (focus != null && focus.getParent() == liveCategories) {
            activeCategory = focus;
            focus.setSelected(true);
        }
        liveSection.setText(name);
        liveItems = Collections.emptyList();
        liveSearch.setText("");
        liveRows.removeAllViews();
        liveRows.addView(label("Cargando catálogo…", 15));
        int mode = guideMode;
        String action = mode == 2 ? "get_series" : "get_" + ACTIONS[mode] + "_streams";
        run(() -> new JSONArray(source.request(action, "category_id", id)), data -> {
            if (request != liveCategoryRequest) return;
            ArrayList<Item> items = new ArrayList<>();
            for (int i = 0; i < data.length(); i++) {
                JSONObject entry = data.optJSONObject(i);
                if (entry == null) continue;
                String itemId = entry.optString(mode == 2 ? "series_id" : "stream_id");
                if (!itemId.matches("[0-9]+")) continue;
                items.add(new Item(KINDS[mode], itemId, entry.optString("name", "Sin título"),
                        entry.optString("container_extension"), "", "", entry.optInt("num"),
                        entry.optString(mode == 2 ? "cover" : "stream_icon"), entry.optString("plot")));
            }
            liveItems = items;
            renderLiveRows(liveSearch.getText().toString());
        }, message -> {
            if (request != liveCategoryRequest) return;
            liveRows.removeAllViews();
            liveRows.addView(label(message, 15));
        });
    }

    private void catalog(int mode, String category, String title) {
        Runnable previous = () -> categories(mode);
        page(TITLES[mode] + " / " + title, previous);
        Provider source = provider;
        String action = mode == 2 ? "get_series" : "get_" + ACTIONS[mode] + "_streams";
        TextView status = label("Cargando catálogo…", 16);
        content.addView(status);
        run(() -> new JSONArray(source.request(action, "category_id", category)), result -> {
            ArrayList<Item> items = new ArrayList<>();
            for (int i = 0; i < result.length(); i++) {
                JSONObject entry = result.optJSONObject(i);
                if (entry == null) continue;
                String id = entry.optString(mode == 2 ? "series_id" : "stream_id");
                if (!id.matches("[0-9]+")) continue;
                items.add(new Item(KINDS[mode], id, entry.optString("name", "Sin título"),
                        entry.optString("container_extension"), "", "", 0));
            }
            showItems(items, item -> {
                Runnable returnToCatalog = () -> catalog(mode, category, title);
                if (mode == 2) seasons(item, returnToCatalog);
                else details(item, returnToCatalog);
            });
        }, message -> status.setText(message));
    }

    private void liveCatalog(String category, List<Item> items, Runnable previous, int mode) {
        screen++;
        back = () -> {
            stopPlayback();
            if (mode == 0) multiSelection.clear();
            livePreview = null;
            liveFocusedChannel = null;
            previous.run();
        };
        liveFull = false;
        tuningOrder = Collections.emptyList();
        guideMode = mode;
        tunedId = "";
        tunedRow = null;
        activeCategory = null;
        LinearLayout root = column();
        root.setBackgroundColor(BG);
        liveHeader = new LinearLayout(this);
        liveHeader.setGravity(Gravity.CENTER_VERTICAL);
        liveHeader.setPadding(dp(26), dp(14), dp(24), dp(12));
        root.addView(liveHeader);
        Button categories = button(liveHeader, "‹ Inicio", back);
        categories.setLayoutParams(new LinearLayout.LayoutParams(dp(95), dp(42)));
        TextView heading = label(mode == 0 ? "Guía en vivo" : TITLES[mode], 26);
        heading.setPadding(dp(18), 0, 0, 0);
        liveHeader.addView(heading);
        if (mode == 0) {
            playerShortcut = button(liveHeader, "Ir al video", () -> livePreview.requestFocus());
            LinearLayout.LayoutParams shortcut = new LinearLayout.LayoutParams(dp(135), dp(42));
            shortcut.setMarginStart(dp(12));
            playerShortcut.setLayoutParams(shortcut);
            playerShortcut.setVisibility(View.GONE);
            mosaicShortcut = button(liveHeader, "", this::launchMosaic);
            LinearLayout.LayoutParams mosaic = new LinearLayout.LayoutParams(dp(193), dp(42));
            mosaic.setMarginStart(dp(9));
            mosaicShortcut.setLayoutParams(mosaic);
            updateMosaicShortcut();
        }

        LinearLayout panels = new LinearLayout(this);
        root.addView(panels, new LinearLayout.LayoutParams(-1, 0, 1));
        liveSidebar = column();
        panels.addView(liveSidebar, new LinearLayout.LayoutParams(0, -1, 8));
        liveSidebar.setOrientation(LinearLayout.HORIZONTAL);
        liveSidebar.setPadding(dp(24), 0, dp(14), dp(16));
        LinearLayout rail = column();
        rail.setBackground(panel(0xff182333, 18));
        rail.setPadding(dp(10), dp(8), dp(2), dp(8));
        liveSidebar.addView(rail, mode == 0 ? new LinearLayout.LayoutParams(dp(182), -1)
                : new LinearLayout.LayoutParams(0, -1, 2));
        rail.addView(label("Categorías", 18));
        ScrollView categoryList = new ScrollView(this);
        rail.addView(categoryList, new LinearLayout.LayoutParams(-1, 0, 1));
        liveCategories = column();
        categoryList.addView(liveCategories);

        LinearLayout channelPane = column();
        channelPane.setPadding(dp(14), dp(8), 0, 0);
        liveSidebar.addView(channelPane, new LinearLayout.LayoutParams(0, -1, mode == 0 ? 1 : 5));
        if (mode == 0) {
            liveInline = new FrameLayout(this);
            liveInline.setBackground(panel(0xff0b1018, 12));
            LinearLayout.LayoutParams videoSpace = new LinearLayout.LayoutParams(-1, dp(184));
            videoSpace.setMargins(0, 0, dp(8), dp(10));
            channelPane.addView(liveInline, videoSpace);
        }
        liveSection = label(category, 18);
        liveSection.setSingleLine();
        liveSection.setEllipsize(android.text.TextUtils.TruncateAt.END);
        channelPane.addView(liveSection);
        liveSearch = editBox(mode == 0 ? "Buscar canal" : "Buscar título", "", InputType.TYPE_CLASS_TEXT);
        channelPane.addView(liveSearch, new LinearLayout.LayoutParams(-1, dp(43)));
        ScrollView list = new ScrollView(this);
        channelPane.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        liveRows = column();
        list.addView(liveRows);

        LinearLayout right = column();
        liveRight = right;
        right.setPadding(0, 0, dp(24), dp(14));
        if (mode != 0) {
            panels.addView(right, new LinearLayout.LayoutParams(0, -1, 4));
            ScrollView detailsScroll = new ScrollView(this);
            right.addView(detailsScroll, new LinearLayout.LayoutParams(-1, -1));
            guideDetails = column();
            guideDetails.setPadding(dp(16), dp(14), dp(10), dp(14));
            guideDetails.setBackground(panel(0xff182333, 18));
            detailsScroll.addView(guideDetails);
            guideDetails.addView(label(mode == 1 ? "Elige una película" : "Elige una serie", 21));
        }
        livePreview = new FrameLayout(this);
        livePreview.setId(View.generateViewId());
        livePreview.setBackgroundColor(Color.BLACK);
        livePreview.setFocusable(true);
        livePreview.setContentDescription("Vista previa · OK para pantalla completa");
        android.graphics.drawable.StateListDrawable border = new android.graphics.drawable.StateListDrawable();
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.TRANSPARENT);
        focused.setStroke(dp(3), ACCENT);
        border.addState(new int[]{android.R.attr.state_focused}, focused);
        border.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        livePreview.setForeground(border);
        livePreview.setOnClickListener(view -> { if (livePlayer != null) setLiveFull(!liveFull); });
        if (mode == 0) {
            right.setPadding(0, 0, 0, 0);
            right.addView(livePreview, new LinearLayout.LayoutParams(-1, -1));
        }
        liveStatus = label("Selecciona un canal para reproducir", 16);
        liveStatus.setGravity(Gravity.CENTER);
        liveStatus.setBackgroundColor(0xb0101a28);
        livePreview.addView(liveStatus, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        if (mode == 0) {
            liveActions = column();
            liveActions.setPadding(dp(8), dp(5), dp(8), dp(5));
            liveActions.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                    new int[]{0xfa101722, 0xd2101722}));
            livePreview.addView(liveActions, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            liveActions.setVisibility(View.GONE);
        }
        if (mode == 0) {
            liveStage = new FrameLayout(this);
            liveStage.addView(root, new FrameLayout.LayoutParams(-1, -1));
            liveInline.addView(right, inlinePlayerParams());
            setContentView(liveStage);
        } else setContentView(root);
        liveItems = items;
        watchQuery(liveSearch, this::renderLiveRows);
    }

    private void renderLiveRows(String query) {
        liveRows.removeAllViews();
        List<Item> matches = matching(liveItems, query);
        if (matches.isEmpty()) liveRows.addView(label("No hay resultados.", 16));
        if (guideMode != 0) {
            posterRows(matches, 0);
            return;
        }
        channelCards(matches, 0);
    }

    private void channelCards(List<Item> items, int start) {
        int end = Math.min(items.size(), start + 30);
        for (int index = start; index < end; index += 5) {
            LinearLayout row = new LinearLayout(this);
            liveRows.addView(row);
            for (int i = index; i < index + 5; i++) {
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(102), 1);
                size.setMargins(0, dp(7), dp(9), 0);
                if (i >= end) {
                    row.addView(new View(this), size);
                    continue;
                }
                Item item = items.get(i);
                LinearLayout tile = column();
                tile.setId(View.generateViewId());
                tile.setTag(item);
                tile.setFocusable(true);
                tile.setPadding(dp(3), dp(3), dp(3), 0);
                tile.setContentDescription(item.title);
                android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
                states.addState(new int[]{android.R.attr.state_focused}, panel(ACCENT, 10));
                states.addState(new int[]{android.R.attr.state_activated}, panel(0xffb999ff, 10));
                states.addState(new int[]{android.R.attr.state_selected}, panel(0xff57a997, 10));
                states.addState(new int[]{}, panel(PANEL, 10));
                tile.setBackground(states);
                if (item.cover.startsWith("https://")) {
                    ImageView logo = poster(item.cover);
                    logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    logo.setPadding(dp(10), dp(5), dp(10), dp(5));
                    logo.setBackgroundColor(0xffecf1f6);
                    tile.addView(logo, new LinearLayout.LayoutParams(-1, 0, 1));
                } else {
                    TextView mark = label("◉", 26);
                    mark.setTextColor(ACCENT);
                    mark.setGravity(Gravity.CENTER);
                    tile.addView(mark, new LinearLayout.LayoutParams(-1, 0, 1));
                }
                TextView name = label(item.title, 12);
                name.setBackgroundColor(BG);
                name.setMaxLines(2);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                name.setGravity(Gravity.CENTER);
                tile.addView(name, new LinearLayout.LayoutParams(-1, dp(36)));
                row.addView(tile, size);
                updateMosaicTile(tile, item);
                if (item.id.equals(tunedId)) {
                    tunedRow = tile;
                    tile.setSelected(true);
                }
                tile.setOnClickListener(view -> {
                    if (item.id.equals(tunedId) && livePlayer != null) {
                        livePreview.requestFocus();
                        return;
                    }
                    if (tunedRow != null) tunedRow.setSelected(false);
                    tunedRow = tile;
                    tile.setSelected(true);
                    liveFocusedChannel = tile;
                    livePreview.setNextFocusLeftId(tile.getId());
                    tuningOrder = items;
                    tunedId = item.id;
                    startLive(item, 0);
                });
            }
        }
        if (end < items.size()) {
            Button[] more = new Button[1];
            more[0] = button(liveRows, "Mostrar más canales", () -> {
                int first = liveRows.indexOfChild(more[0]);
                liveRows.removeView(more[0]);
                channelCards(items, end);
                ((LinearLayout) liveRows.getChildAt(first)).getChildAt(0).requestFocus();
            });
        }
    }

    private int guideDetailRequest;

    private void posterRows(List<Item> items, int start) {
        int end = Math.min(items.size(), start + 18);
        for (int i = start; i < end; i += 3) {
            LinearLayout row = new LinearLayout(this);
            liveRows.addView(row);
            for (int j = i; j < Math.min(i + 3, end); j++) {
                Item item = items.get(j);
                LinearLayout tile = column();
                tile.setFocusable(true);
                tile.setContentDescription(item.title);
                tile.setPadding(dp(2), dp(2), dp(2), dp(2));
                android.graphics.drawable.StateListDrawable outline = new android.graphics.drawable.StateListDrawable();
                outline.addState(new int[]{android.R.attr.state_focused}, panel(ACCENT, 8));
                outline.addState(new int[]{}, panel(PANEL, 8));
                tile.setBackground(outline);
                tile.setOnClickListener(v -> showGuideDetails(item));
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
                size.setMargins(0, dp(6), dp(7), 0);
                row.addView(tile, size);
                ImageView image = poster(item.cover);
                tile.addView(image, new LinearLayout.LayoutParams(-1, dp(134)));
                TextView title = label(item.title, 12);
                title.setMaxLines(2);
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                title.setBackgroundColor(BG);
                tile.addView(title, new LinearLayout.LayoutParams(-1, dp(44)));
            }
        }
        if (end < items.size()) {
            Button[] next = new Button[1];
            next[0] = button(liveRows, "Mostrar más", () -> {
                int first = liveRows.indexOfChild(next[0]);
                liveRows.removeView(next[0]);
                posterRows(items, end);
                ((LinearLayout) liveRows.getChildAt(first)).getChildAt(0).requestFocus();
            });
        }
    }

    private ImageView poster(String url) {
        ImageView view = new ImageView(this);
        view.setBackgroundColor(0xff29364a);
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (!url.startsWith("https://")) return view;
        android.graphics.Bitmap cached = posters.get(url);
        if (cached != null) { view.setImageBitmap(cached); return view; }
        artwork.execute(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(3500);
                connection.setReadTimeout(4000);
                try (InputStream stream = connection.getInputStream()) {
                    android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
                    options.inSampleSize = 2;
                    android.graphics.Bitmap image = android.graphics.BitmapFactory.decodeStream(stream, null, options);
                    if (image == null) return;
                    posters.put(url, image);
                    handler.post(() -> view.setImageBitmap(image));
                } finally { connection.disconnect(); }
            } catch (IOException ignored) {}
        });
        return view;
    }

    private void showGuideDetails(Item item) {
        int request = ++guideDetailRequest;
        guideDetails.removeAllViews();
        LinearLayout heading = new LinearLayout(this);
        guideDetails.addView(heading);
        heading.addView(poster(item.cover), new LinearLayout.LayoutParams(dp(85), dp(125)));
        LinearLayout text = column();
        text.setPadding(dp(12), 0, 0, 0);
        heading.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        text.addView(label(item.title, 22));
        if (!item.plot.isEmpty() && !item.plot.equals("null")) {
            TextView summary = label(item.plot, 14);
            summary.setMaxLines(4);
            summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
            summary.setTextColor(MUTED);
            text.addView(summary);
        }
        if (item.kind.equals("movie")) {
            addGuidePlaybackButtons(item);
            shelfButtons(guideDetails, item);
            return;
        }
        shelfButtons(guideDetails, item);
        TextView status = label("Cargando temporadas…", 16);
        guideDetails.addView(status);
        Provider source = provider;
        run(() -> episodes(source, item), groups -> {
            if (request != guideDetailRequest) return;
            status.setVisibility(View.GONE);
            if (groups.isEmpty()) { guideDetails.addView(label("No hay episodios disponibles.", 16)); return; }
            ArrayList<Integer> seasons = new ArrayList<>(groups.keySet());
            LinearLayout episodesPanel = column();
            Button[] seasonButton = new Button[1];
            Result<Integer> loadSeason = number -> {
                seasonButton[0].setText("Temporada " + number + "  ▾");
                episodesPanel.removeAllViews();
                appendItems(episodesPanel, groups.get(number), 0, this::guidePlaybackActions);
            };
            seasonButton[0] = button(guideDetails, "Temporada", () -> {
                String[] labels = new String[seasons.size()];
                for (int i = 0; i < labels.length; i++) labels[i] = "Temporada " + seasons.get(i);
                new AlertDialog.Builder(this).setTitle("Elegir temporada")
                        .setItems(labels, (dialog, index) -> loadSeason.accept(seasons.get(index))).show();
            });
            guideDetails.addView(episodesPanel);
            loadSeason.accept(seasons.get(0));
        }, message -> { if (request == guideDetailRequest) status.setText(message); });
    }

    private void guidePlaybackActions(Item item) {
        guideDetails.removeAllViews();
        guideDetails.addView(label(item.title, 23));
        addGuidePlaybackButtons(item);
        shelfButtons(guideDetails, item);
        button(guideDetails, "‹ Volver a temporadas", () ->
                showGuideDetails(new Item("series", item.seriesId, item.seriesTitle, "", "", "", 0)));
    }

    private void addGuidePlaybackButtons(Item item) {
        JSONObject saved = record(item);
        int position = saved.optInt("position");
        int mode = guideMode;
        Runnable returnToGuide = () -> openGuide(mode, null);
        if (position > 0) button(guideDetails, "Continuar desde " + time(position),
                () -> play(item, position, returnToGuide)).requestFocus();
        Button play = button(guideDetails, position > 0 ? "Ver desde el inicio" : "Reproducir",
                () -> play(item, 0, returnToGuide));
        if (position == 0) play.requestFocus();
    }

    private void startLive(Item item, int attempt) {
        stopPlayback();
        playing = item;
        if (attempt == 0) {
            playerShortcut.setVisibility(View.VISIBLE);
            renderLiveActions(item);
        }
        String[] formats = {"ts", "m3u8", ""};
        if (attempt == formats.length) {
            liveStatus.setText("Este canal no respondió. Prueba otro canal.");
            liveStatus.setVisibility(View.VISIBLE);
            return;
        }
        liveStatus.setText("Cargando canal… (" + (attempt + 1) + "/" + formats.length + ")");
        liveStatus.setVisibility(View.VISIBLE);
        int request = liveRequest;
        Provider source = provider;
        String format = formats[attempt];
        run(() -> source.resolveLive(item, format), uri -> {
            if (request == liveRequest) renderLive(item, attempt, format, uri);
        }, message -> {
            if (request == liveRequest) startLive(item, attempt + 1);
        });
    }

    private void renderLiveActions(Item item) {
        liveActions.removeAllViews();
        liveTitle = label(item.title, liveFull ? 23 : 13);
        if (liveFull) liveTitle.setPadding(dp(20), dp(8), dp(8), dp(8));
        liveTitle.setSingleLine();
        liveTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        liveActions.addView(liveTitle);
        LinearLayout row = new LinearLayout(this);
        liveControlRow = row;
        liveActions.addView(row);
        expandLiveButton = playerControl(row, "⛶", liveFull ? "Minimizar" : "Pantalla completa", () -> {
            if (livePlayer != null) setLiveFull(!liveFull);
        });
        playerControl(row, liveFull ? "♫" : "Audio", "Pistas de audio", () -> liveTracks(androidx.media3.common.C.TRACK_TYPE_AUDIO));
        playerControl(row, liveFull ? "▣" : "Video", "Resolución", () -> liveTracks(androidx.media3.common.C.TRACK_TYPE_VIDEO));
        playerControl(row, liveFull ? "ⓘ" : "Info", "Datos de la señal", this::liveSignal);
        playerControl(row, "⋯", "Más opciones", () -> liveOptions(item));
        if (liveFull) {
            TextView hint = label("← / →  Elegir control      OK  Abrir", 13);
            hint.setTextColor(MUTED);
            hint.setGravity(Gravity.CENTER);
            liveActions.addView(hint);
        }
    }

    private Button playerControl(LinearLayout row, String text, String description, Runnable click) {
        Button control = button(row, text, click);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(53), dp(34));
        size.setMarginEnd(dp(3));
        control.setLayoutParams(size);
        control.setPadding(0, 0, 0, 0);
        control.setMinimumWidth(0);
        control.setMinWidth(0);
        control.setTextSize(13);
        control.setGravity(Gravity.CENTER);
        control.setContentDescription(description);
        if (liveFull) {
            LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, dp(63), 1);
            wide.setMargins(dp(7), 0, dp(7), 0);
            control.setLayoutParams(wide);
            control.setSingleLine(false);
            control.setMaxLines(2);
            android.text.SpannableString caption = new android.text.SpannableString(text + "\n" + description);
            caption.setSpan(new android.text.style.RelativeSizeSpan(1.8f), 0, text.length(), 0);
            control.setText(caption);
        }
        return control;
    }

    private void focusPlayerControl(int direction) {
        int focused = liveControlRow.indexOfChild(getCurrentFocus());
        int count = liveControlRow.getChildCount();
        int next = focused < 0 ? 0 : Math.floorMod(focused + direction, count);
        liveControlRow.getChildAt(next).requestFocus();
    }

    private void stepLiveChannel(int direction) {
        List<Item> order = tuningOrder.isEmpty() ? liveItems : tuningOrder;
        if (order.size() < 2) return;
        int current = -1;
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).id.equals(tunedId)) { current = i; break; }
        }
        int next = current < 0 ? (direction > 0 ? 0 : order.size() - 1)
                : Math.floorMod(current + direction, order.size());
        Item item = order.get(next);
        boolean controlsVisible = liveActions.getVisibility() == View.VISIBLE;
        if (tunedRow != null) tunedRow.setSelected(false);
        tunedId = item.id;
        renderLiveRows(liveSearch.getText().toString());
        liveFocusedChannel = tunedRow;
        startLive(item, 0);
        livePreview.requestFocus();
        if (controlsVisible) {
            revealPlayerControls();
            focusPlayerControl(1);
        }
    }

    private void liveOptions(Item item) {
        String[] options = {shelfLabel("favorites", item), shelfLabel("planned", item),
                multiSelection.containsKey(item.id) ? "Quitar del mosaico" : "Sumar al mosaico",
                "Multipantalla · " + multiSelection.size(), "Cerrar reproductor"};
        new AlertDialog.Builder(this).setTitle(item.title).setItems(options, (dialog, option) -> {
            if (option == 0 || option == 1) {
                toggleSaved(option == 0 ? "favorites" : "planned", item, () -> {});
            } else if (option == 2) toggleMosaic(item);
            else if (option == 3) launchMosaic();
            else {
                if (liveFull) setLiveFull(false);
                closeMiniPlayer();
            }
        }).show();
    }

    private void toggleMosaic(Item item) {
        boolean removing = multiSelection.containsKey(item.id);
        if (removing) multiSelection.remove(item.id);
        else if (multiSelection.size() < 4) multiSelection.put(item.id, item);
        else {
            Toast.makeText(this, "El mosaico admite hasta cuatro canales.", Toast.LENGTH_SHORT).show();
            return;
        }
        updateMosaicShortcut();
        for (int i = 0; i < liveRows.getChildCount(); i++) {
            View row = liveRows.getChildAt(i);
            if (!(row instanceof LinearLayout)) continue;
            LinearLayout tiles = (LinearLayout) row;
            for (int j = 0; j < tiles.getChildCount(); j++) {
                View tile = tiles.getChildAt(j);
                if (tile.getTag() instanceof Item && item.id.equals(((Item) tile.getTag()).id)) {
                    updateMosaicTile((LinearLayout) tile, item);
                }
            }
        }
        Toast.makeText(this, removing ? "Canal quitado del mosaico." : "Canal añadido al mosaico.",
                Toast.LENGTH_SHORT).show();
    }

    private void updateMosaicTile(LinearLayout tile, Item item) {
        boolean marked = multiSelection.containsKey(item.id);
        tile.setActivated(marked);
        ((TextView) tile.getChildAt(1)).setText(marked ? "✓ " + item.title : item.title);
        tile.setContentDescription(marked ? item.title + ", seleccionado para multipantalla" : item.title);
    }

    private void updateMosaicShortcut() {
        mosaicShortcut.setText("Multipantalla · " + multiSelection.size() + "/4");
    }

    private void launchMosaic() {
        if (multiSelection.size() >= 2) {
            openMulti(new ArrayList<>(multiSelection.values()));
        } else {
            new AlertDialog.Builder(this).setTitle("Multipantalla")
                    .setMessage("Mantén OK durante 3 segundos sobre cada canal. Marca de 2 a 4 y vuelve aquí para reproducirlos.")
                    .setPositiveButton("Entendido", null).show();
        }
    }

    private void liveTracks(int type) {
        ExoPlayer player = livePlayer;
        if (player == null) return;
        List<String> names = new ArrayList<>();
        List<androidx.media3.common.TrackSelectionOverride> choices = new ArrayList<>();
        boolean audio = type == androidx.media3.common.C.TRACK_TYPE_AUDIO;
        names.add("Automático");
        choices.add(null);
        for (androidx.media3.common.Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                androidx.media3.common.Format format = group.getTrackFormat(i);
                String name = audio
                        ? format.label != null ? format.label : format.language != null
                        ? Locale.forLanguageTag(format.language).getDisplayLanguage() : "Pista " + (i + 1)
                        : resolution(format);
                names.add((group.isTrackSelected(i) ? "✓  " : "") + name);
                choices.add(new androidx.media3.common.TrackSelectionOverride(group.getMediaTrackGroup(), i));
            }
        }
        if (choices.size() == 1) {
            new AlertDialog.Builder(this).setTitle(audio ? "Audio" : "Resolución")
                    .setMessage("La señal todavía no informa pistas disponibles.")
                    .setPositiveButton("Cerrar", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle(audio ? "Pistas de audio" : "Resolución")
                .setItems(names.toArray(new String[0]), (dialog, index) -> {
                    if (livePlayer != player) return;
                    androidx.media3.common.TrackSelectionParameters.Builder params =
                            player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(type);
                    if (choices.get(index) != null) params.setOverrideForType(choices.get(index));
                    player.setTrackSelectionParameters(params.build());
                }).show();
    }

    private String resolution(androidx.media3.common.Format format) {
        if (format == null || format.height <= 0 || format.width <= 0) return "Resolución sin datos";
        String result = format.width + " × " + format.height;
        if (format.frameRate > 0) result += " · " + Math.round(format.frameRate) + " fps";
        if (format.bitrate > 0) result += String.format(Locale.getDefault(), " · %.1f Mb/s", format.bitrate / 1000000f);
        return result;
    }

    private void liveSignal() {
        ExoPlayer player = livePlayer;
        if (player == null) return;
        long delay = player.getCurrentLiveOffset();
        String lag = delay == androidx.media3.common.C.TIME_UNSET ? "No informado por la señal"
                : String.format(Locale.getDefault(), "%.1f s", delay / 1000f);
        String buffer = String.format(Locale.getDefault(), "%.1f s", player.getTotalBufferedDuration() / 1000f);
        new AlertDialog.Builder(this).setTitle("Datos de la señal")
                .setMessage(resolution(player.getVideoFormat()) + "\n\nRetraso respecto al directo  " + lag
                        + "\nVideo en búfer  " + buffer)
                .setPositiveButton("Cerrar", null).show();
    }

    private void closeMiniPlayer() {
        stopPlayback();
        playerShortcut.setVisibility(View.GONE);
        liveStatus.setText("Selecciona un canal para reproducir");
        liveStatus.setVisibility(View.VISIBLE);
        if (tunedRow != null) tunedRow.setSelected(false);
        tunedId = "";
        if (liveFocusedChannel == null || !liveFocusedChannel.requestFocus()) liveSearch.requestFocus();
    }

    private void openMulti(List<Item> channels) {
        stopPlayback();
        livePreview = null;
        screen++;
        int ticket = screen;
        multiAudio = 0;
        back = () -> {
            releaseMulti();
            liveGuide(channels.get(0));
        };
        LinearLayout root = column();
        root.setBackgroundColor(BG);
        LinearLayout header = new LinearLayout(this);
        root.addView(header);
        playbackButton(header, "‹ Volver a TV en vivo", back);
        TextView audio = label("Audio · " + channels.get(0).title, 16);
        header.addView(audio, new LinearLayout.LayoutParams(0, -2, 2));
        setContentView(root);
        Provider source = provider;
        for (int first = 0; first < channels.size(); first += 2) {
            LinearLayout row = new LinearLayout(this);
            root.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            for (int index = first; index < Math.min(first + 2, channels.size()); index++) {
                int slot = index;
                Item channel = channels.get(index);
                FrameLayout tile = new FrameLayout(this);
                tile.setBackgroundColor(Color.BLACK);
                tile.setFocusable(true);
                tile.setContentDescription(channel.title + ", activar audio");
                LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(0, -1, 1);
                position.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(tile, position);
                multiTiles.add(tile);
                multiPlayers.add(null);
                android.graphics.drawable.StateListDrawable focus = new android.graphics.drawable.StateListDrawable();
                GradientDrawable outline = panel(Color.TRANSPARENT, 0);
                outline.setStroke(dp(3), ACCENT);
                focus.addState(new int[]{android.R.attr.state_focused}, outline);
                focus.addState(new int[]{}, panel(Color.TRANSPARENT, 0));
                tile.setForeground(focus);
                TextView title = label(channel.title + " · Cargando…", 15);
                title.setBackgroundColor(0xcc101722);
                tile.addView(title, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
                tile.setOnClickListener(v -> {
                    multiAudio = slot;
                    audio.setText("Audio · " + channel.title);
                    for (int i = 0; i < multiPlayers.size(); i++) {
                        ExoPlayer player = multiPlayers.get(i);
                        if (player != null) player.setVolume(i == slot ? 1 : 0);
                    }
                });
                if (index == 0) tile.requestFocus();
                loadMulti(source, ticket, slot, channel, title, 0);
            }
        }
    }

    private void loadMulti(Provider source, int ticket, int slot, Item channel, TextView title, int attempt) {
        if (ticket != screen) return;
        if (attempt == 2) {
            title.setText(channel.title + " · Señal no disponible");
            return;
        }
        String format = attempt == 0 ? "ts" : "m3u8";
        run(() -> source.resolveLive(channel, format), uri -> {
            FrameLayout tile = multiTiles.get(slot);
            SurfaceView surface = new SurfaceView(this);
            tile.addView(surface, 0, new FrameLayout.LayoutParams(-1, -1));
            ExoPlayer player = new ExoPlayer.Builder(this)
                    .setMediaSourceFactory(new DefaultMediaSourceFactory(new DefaultHttpDataSource.Factory()
                            .setConnectTimeoutMs(6500).setReadTimeoutMs(8000))).build();
            multiPlayers.set(slot, player);
            player.setVideoSurfaceView(surface);
            player.setVolume(slot == multiAudio ? 1 : 0);
            player.addListener(new Player.Listener() {
                @Override public void onRenderedFirstFrame() {
                    title.setText(channel.title);
                    storeProgress(channel, 0, false);
                    android.util.Log.i("SalaTVLive", "Multiview first frame, tile " + slot);
                }
                @Override public void onPlayerError(PlaybackException error) {
                    handler.post(() -> {
                        if (ticket != screen || multiPlayers.get(slot) != player) return;
                        player.release();
                        multiPlayers.set(slot, null);
                        tile.removeView(surface);
                        loadMulti(source, ticket, slot, channel, title, attempt + 1);
                    });
                }
            });
            MediaItem.Builder media = new MediaItem.Builder().setUri(uri);
            if (attempt == 1) media.setMimeType(MimeTypes.APPLICATION_M3U8);
            player.setMediaItem(media.build());
            player.prepare();
            player.play();
        }, message -> loadMulti(source, ticket, slot, channel, title, attempt + 1));
    }

    private void releaseMulti() {
        for (ExoPlayer player : multiPlayers) if (player != null) player.release();
        multiPlayers.clear();
        multiTiles.clear();
    }

    private void renderLive(Item item, int attempt, String format, Uri uri) {
        liveSurface = new SurfaceView(this);
        livePreview.addView(liveSurface, 0, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setConnectTimeoutMs(6500).setReadTimeoutMs(8000);
        ExoPlayer current = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http)).build();
        livePlayer = current;
        current.setVideoSurfaceView(liveSurface);
        Runnable retry = () -> { if (livePlayer == current) startLive(item, attempt + 1); };
        current.addListener(new Player.Listener() {
            @Override public void onRenderedFirstFrame() {
                if (livePlayer != current) return;
                handler.removeCallbacks(retry);
                liveStatus.setVisibility(View.GONE);
                storeProgress(0, false);
                android.util.Log.i("SalaTVLive", "First video frame rendered");
            }

            @Override public void onPlayerError(PlaybackException error) {
                android.util.Log.w("SalaTVLive", error.getErrorCodeName());
                handler.post(retry);
            }

            @Override public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) handler.post(retry);
            }
        });
        liveTimeout = retry;
        handler.postDelayed(retry, 14000);
        MediaItem.Builder media = new MediaItem.Builder().setUri(uri);
        if ("m3u8".equals(format)) media.setMimeType(MimeTypes.APPLICATION_M3U8);
        current.setMediaItem(media.build());
        current.prepare();
        current.play();
    }

    private void setLiveFull(boolean full) {
        liveFull = full;
        int visibility = full ? View.GONE : View.VISIBLE;
        liveSidebar.setVisibility(visibility);
        liveHeader.setVisibility(visibility);
        if (full) {
            liveInline.removeView(liveRight);
            liveStage.addView(liveRight, new FrameLayout.LayoutParams(-1, -1));
        } else {
            liveStage.removeView(liveRight);
            liveInline.addView(liveRight, inlinePlayerParams());
        }
        livePreview.setContentDescription(full ? "Volver a los canales" : "Vista previa · OK para pantalla completa");
        renderLiveActions(playing);
        handler.removeCallbacks(hideLiveOverlay);
        liveActions.setVisibility(View.GONE);
        if (full || liveFocusedChannel == null) livePreview.requestFocus();
        else if (!liveFocusedChannel.requestFocus()) liveSidebar.requestFocus();
    }

    private void revealPlayerControls() {
        handler.removeCallbacks(hideLiveOverlay);
        liveActions.setVisibility(View.VISIBLE);
        if (liveFull) handler.postDelayed(hideLiveOverlay, 7000);
    }

    private FrameLayout.LayoutParams inlinePlayerParams() {
        return new FrameLayout.LayoutParams(dp(327), -1, Gravity.CENTER);
    }

    private void showItems(List<Item> items, Result<Item> select) {
        content.removeAllViews();
        EditText filter = field("Buscar en esta lista", "", InputType.TYPE_CLASS_TEXT);
        LinearLayout rows = column();
        content.addView(rows);
        Result<String> render = query -> {
            rows.removeAllViews();
            List<Item> matches = matching(items, query);
            if (matches.isEmpty()) rows.addView(label("No hay resultados.", 16));
            appendItems(rows, matches, 0, select);
        };
        render.accept("");
        if (rows.getChildCount() > 0) rows.getChildAt(0).requestFocus();
        watchQuery(filter, render);
    }

    private static List<Item> matching(List<Item> items, String query) {
        ArrayList<Item> matches = new ArrayList<>();
        String search = query.trim().toLowerCase(Locale.ROOT);
        for (Item item : items) {
            if (item.title.toLowerCase(Locale.ROOT).contains(search)) matches.add(item);
        }
        return matches;
    }

    private void watchQuery(EditText field, Result<String> render) {
        field.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { render.accept(s.toString()); }
            public void afterTextChanged(android.text.Editable s) {}
        });
    }

    private void appendItems(LinearLayout rows, List<Item> items, int start, Result<Item> select) {
        int end = Math.min(start + 50, items.size());
        Button first = null;
        for (int i = start; i < end; i++) {
            Item item = items.get(i);
            boolean channel = item.kind.equals("live");
            String title = channel && item.episode > 0 ? item.episode + "   " + item.title : item.title;
            Button row = button(rows, title, () -> select.accept(item));
            if (channel && item.id.equals(tunedId)) {
                tunedRow = row;
                row.setSelected(true);
            }
            if (first == null) first = row;
        }
        if (start > 0 && first != null) first.requestFocus();
        if (end < items.size()) {
            Button[] next = new Button[1];
            next[0] = button(rows, "Mostrar más", () -> {
                rows.removeView(next[0]);
                appendItems(rows, items, end, select);
            });
        }
    }

    private void seasons(Item series, Runnable previous) {
        page(series.title, previous);
        Provider source = provider;
        TextView status = label("Cargando temporadas…", 16);
        content.addView(status);
        run(() -> episodes(source, series), groups -> {
            content.removeAllViews();
            if (groups.isEmpty()) content.addView(label("El proveedor no devolvió episodios.", 16));
            for (Map.Entry<Integer, List<Item>> season : groups.entrySet()) {
                Button entry = button(content, "Temporada " + season.getKey(), () -> {
                    page(series.title + " / Temporada " + season.getKey(), () -> seasons(series, previous));
                    showItems(season.getValue(), item -> details(item, backToSeason(series, previous, season)));
                });
                if (content.getChildCount() == 1) entry.requestFocus();
            }
        }, message -> status.setText(message));
    }

    private Runnable backToSeason(Item series, Runnable previous, Map.Entry<Integer, List<Item>> season) {
        return () -> {
            page(series.title + " / Temporada " + season.getKey(), () -> seasons(series, previous));
            showItems(season.getValue(), item -> details(item, backToSeason(series, previous, season)));
        };
    }

    private static TreeMap<Integer, List<Item>> episodes(Provider source, Item series) throws Exception {
        Object raw = new JSONObject(source.request("get_series_info", "series_id", series.id)).opt("episodes");
        return parseEpisodes(raw, series);
    }

    private static TreeMap<Integer, List<Item>> parseEpisodes(Object raw, Item series) {
        TreeMap<Integer, List<Item>> groups = new TreeMap<>();
        if (raw instanceof JSONObject) {
            JSONObject object = (JSONObject) raw;
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                addEpisodes(groups, object.optJSONArray(key), series, number(key, 1));
            }
        } else if (raw instanceof JSONArray) {
            JSONArray array = (JSONArray) raw;
            for (int i = 0; i < array.length(); i++) {
                Object entry = array.opt(i);
                if (entry instanceof JSONArray) {
                    JSONArray season = (JSONArray) entry;
                    JSONObject first = season.optJSONObject(0);
                    addEpisodes(groups, season, series, first == null ? i + 1 : first.optInt("season", i + 1));
                }
                if (entry instanceof JSONObject) {
                    JSONObject episode = (JSONObject) entry;
                    addEpisodes(groups, new JSONArray().put(episode), series, episode.optInt("season", 1));
                }
            }
        }
        for (List<Item> group : groups.values()) group.sort(Comparator.comparingInt(item -> item.episode));
        return groups;
    }

    private static void addEpisodes(TreeMap<Integer, List<Item>> groups, JSONArray list, Item series, int season) {
        if (list == null) return;
        for (int i = 0; i < list.length(); i++) {
            JSONObject value = list.optJSONObject(i);
            if (value == null || !value.optString("id").matches("[0-9]+")) continue;
            int episode = value.optInt("episode_num", i + 1);
            String title = series.title + " · T" + season + " E" + episode + " · " + value.optString("title", "Episodio");
            Item item = new Item("episode", value.optString("id"), title,
                    value.optString("container_extension"), series.id, series.title, episode);
            groups.computeIfAbsent(season, key -> new ArrayList<>()).add(item);
        }
    }

    private static int number(String value, int fallback) {
        try { return Integer.parseInt(value); } catch (NumberFormatException e) { return fallback; }
    }

    private void details(Item item, Runnable previous) {
        if (item.kind.equals("live")) {
            play(item, 0, previous);
            return;
        }
        page(item.title, previous);
        JSONObject saved = record(item);
        int savedPosition = saved.optInt("position");
        if (saved.optBoolean("finished")) content.addView(label("Visto", 18));
        if (savedPosition > 0 && !saved.optBoolean("finished")) {
            button(content, "Continuar desde " + time(savedPosition),
                    () -> play(item, savedPosition, () -> details(item, previous))).requestFocus();
        }
        Button start = button(content, savedPosition > 0 ? "Ver desde el inicio" : "Reproducir",
                () -> play(item, 0, () -> details(item, previous)));
        if (savedPosition == 0 || saved.optBoolean("finished")) start.requestFocus();
        shelfButtons(content, item);
        button(content, "Volver", previous);
    }

    private JSONObject record(Item item) {
        try { return new JSONObject(progress.getString(key(item), "{}")); }
        catch (JSONException e) { return new JSONObject(); }
    }

    private String key(Item item) {
        String legacy = provider.id + "|" + item.kind + "|" + item.seriesId + "|" + item.id;
        return userProfile.equals("default") ? legacy : userProfile + "|" + legacy;
    }

    private void play(Item item, int start, Runnable previous) {
        screen++;
        livePreview = null;
        playbackBack = previous;
        playing = item;
        position = start;
        prepared = false;
        resumeOnReturn = false;
        LinearLayout root = column();
        root.setBackgroundColor(Color.BLACK);
        FrameLayout frame = new FrameLayout(this);
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        video = new VideoView(this);
        frame.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        positionLabel = label(item.title + " · Cargando…", 16);
        root.addView(positionLabel);
        LinearLayout controls = new LinearLayout(this);
        root.addView(controls);
        playPause = playbackButton(controls, "Pausar", this::toggle);
        if (!item.kind.equals("live")) {
            playbackButton(controls, "Retroceder 15 s", () -> seek(-15000));
            playbackButton(controls, "Avanzar 15 s", () -> seek(15000));
        }
        playbackButton(controls, "Salir", this::leavePlayback);
        setContentView(root);
        playPause.requestFocus();
        VideoView current = video;
        video.setOnPreparedListener(player -> {
            if (video != current) return;
            prepared = true;
            if (position > 0) video.seekTo(position);
            storeProgress(position, false);
            updateControls();
        });
        video.setOnCompletionListener(player -> {
            if (video != current) return;
            saveProgress(true);
            stopPlayback();
            if (item.kind.equals("episode")) finished(item, previous);
            else previous.run();
        });
        video.setOnErrorListener((player, error, extra) -> {
            if (video != current) return true;
            leavePlayback();
            new AlertDialog.Builder(this).setMessage("No se pudo reproducir este contenido.")
                    .setPositiveButton("Aceptar", null).show();
            return true;
        });
        video.setVideoURI(provider.stream(item));
        video.start();
        handler.postDelayed(checkpoint, 3000);
    }

    private Button playbackButton(LinearLayout row, String title, Runnable action) {
        Button control = button(row, title, action);
        control.setLayoutParams(new LinearLayout.LayoutParams(0, dp(48), 1));
        return control;
    }

    private void finished(Item item, Runnable previous) {
        page(item.title, previous);
        content.addView(label("Episodio visto", 20));
        Button close = button(content, "Volver", previous);
        close.requestFocus();
        Provider source = provider;
        Item series = new Item("series", item.seriesId, item.seriesTitle, "", "", "", 0);
        run(() -> episodes(source, series), groups -> {
            ArrayList<Item> ordered = new ArrayList<>();
            for (List<Item> group : groups.values()) ordered.addAll(group);
            for (int i = 0; i + 1 < ordered.size(); i++) {
                if (ordered.get(i).id.equals(item.id)) {
                    Item next = ordered.get(i + 1);
                    button(content, "Siguiente · " + next.title, () -> details(next, previous)).requestFocus();
                    break;
                }
            }
        }, message -> content.addView(label(message, 16)));
    }

    private void toggle() {
        if (video == null || !prepared) return;
        if (video.isPlaying()) {
            video.pause();
            saveProgress(false);
        } else video.start();
        updateControls();
    }

    private void seek(int change) {
        if (video == null || !prepared || playing.kind.equals("live")) return;
        int duration = video.getDuration();
        if (duration <= 0) return;
        position = Math.max(0, Math.min(duration - 1, video.getCurrentPosition() + change));
        video.seekTo(position);
        storeProgress(position, false);
        updateControls();
    }

    private void updateControls() {
        String time = playing.kind.equals("live") ? "En vivo" : time(video.getCurrentPosition());
        if (prepared) positionLabel.setText(playing.title + " · " + time);
        if (prepared) playPause.setText(video.isPlaying() ? "Pausar" : "Reproducir");
    }

    private void saveProgress(boolean finished) {
        if (!prepared || playing.kind.equals("live")) return;
        int current = video.getCurrentPosition();
        if (current == 0 && position > 0 && !finished) return;
        position = current;
        storeProgress(current, finished);
    }

    private void storeProgress(int current, boolean finished) {
        storeProgress(playing, current, finished);
    }

    private void storeProgress(Item item, int current, boolean finished) {
        try {
            JSONObject data = item.write();
            data.put("position", finished ? 0 : current).put("finished", finished)
                    .put("profile", provider.id).put("viewer", userProfile).put("updated", System.currentTimeMillis());
            progress.edit().putString(key(item), data.toString()).apply();
        } catch (JSONException ignored) {}
    }

    private void leavePlayback() {
        saveProgress(false);
        stopPlayback();
        playbackBack.run();
    }

    private void stopPlayback() {
        liveRequest++;
        handler.removeCallbacks(checkpoint);
        if (liveTimeout != null) handler.removeCallbacks(liveTimeout);
        if (livePlayer != null) {
            livePlayer.release();
            livePlayer = null;
            livePreview.removeView(liveSurface);
            liveSurface = null;
        }
        if (video != null) {
            video.stopPlayback();
            if (livePreview != null) livePreview.removeView(video);
        }
        video = null;
        prepared = false;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int pressedKey = event.getKeyCode();
        if (pressedKey == KeyEvent.KEYCODE_DPAD_CENTER || pressedKey == KeyEvent.KEYCODE_ENTER) {
            if (pressedChannel != null && event.getAction() == KeyEvent.ACTION_UP) {
                View tile = pressedChannel;
                boolean open = !mosaicLongPressHandled && !event.isCanceled() && tile.hasFocus();
                cancelChannelPress();
                if (open) tile.performClick();
                return true;
            }
            View focus = getCurrentFocus();
            if (!liveFull && livePreview != null && guideMode == 0 && focus != null
                    && focus.getTag() instanceof Item && event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) {
                    pressedChannel = focus;
                    mosaicLongPressHandled = false;
                    handler.postDelayed(markMosaicChannel, 3000);
                }
                return true;
            }
        }
        if (liveFull && livePreview != null && event.getAction() == KeyEvent.ACTION_DOWN) {
            int key = event.getKeyCode();
            boolean visible = liveActions.getVisibility() == View.VISIBLE;
            if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                int direction = key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1;
                if (visible) {
                    revealPlayerControls();
                    focusPlayerControl(direction);
                } else if (event.getRepeatCount() == 0) stepLiveChannel(direction);
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_UP) {
                revealPlayerControls();
                if (!liveControlRow.hasFocus()) focusPlayerControl(1);
                return true;
            }
            if (visible && key != KeyEvent.KEYCODE_BACK) revealPlayerControls();
        }
        if (livePreview == null && video != null && event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: toggle(); return true;
                case KeyEvent.KEYCODE_MEDIA_PAUSE: if (video.isPlaying()) toggle(); return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY: if (prepared && !video.isPlaying()) toggle(); return true;
                case KeyEvent.KEYCODE_MEDIA_STOP: leavePlayback(); return true;
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: seek(15000); return true;
                case KeyEvent.KEYCODE_MEDIA_REWIND: seek(-15000); return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public void onBackPressed() {
        cancelChannelPress();
        if (livePreview != null && liveFull) setLiveFull(false);
        else if (livePreview != null) back.run();
        else if (video != null) leavePlayback();
        else back.run();
    }

    @Override protected void onPause() {
        cancelChannelPress();
        for (ExoPlayer player : multiPlayers) if (player != null) player.pause();
        if (livePlayer != null) livePlayer.pause();
        if (video != null) {
            resumeOnReturn = video.isPlaying();
            if (resumeOnReturn) video.pause();
            if (livePreview == null) saveProgress(false);
            handler.removeCallbacks(checkpoint);
        }
        super.onPause();
    }

    private void cancelChannelPress() {
        handler.removeCallbacks(markMosaicChannel);
        pressedChannel = null;
        mosaicLongPressHandled = false;
    }

    @Override protected void onResume() {
        super.onResume();
        for (ExoPlayer player : multiPlayers) if (player != null) player.play();
        if (livePlayer != null) livePlayer.play();
        if (video != null) {
            if (resumeOnReturn) video.start();
            if (livePreview == null) handler.post(checkpoint);
        }
    }

    @Override protected void onDestroy() {
        stopPlayback();
        releaseMulti();
        network.shutdownNow();
        artwork.shutdownNow();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private static String time(int milliseconds) {
        int seconds = Math.max(milliseconds, 0) / 1000;
        if (seconds >= 3600) return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static javax.crypto.SecretKey profileKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY)) return (javax.crypto.SecretKey) store.getKey(KEY, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private static String seal(String text) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, profileKey());
        return Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "."
                + Base64.encodeToString(cipher.doFinal(text.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
    }

    private static String unseal(String text) throws Exception {
        String[] parts = text.split("\\.", 2);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, profileKey(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    private static final class ProviderError extends IOException {
        ProviderError(String message) { super(message); }
    }

    private static final class Provider {
        final String server, user, password, id;

        Provider(String server, String user, String password) throws Exception {
            URI uri = new URI(server);
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null || user.isEmpty() || password.isEmpty())
                throw new IllegalArgumentException();
            this.server = server.replaceAll("/+$", "");
            this.user = user;
            this.password = password;
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest((this.server + "\n" + user).getBytes(StandardCharsets.UTF_8));
            id = Base64.encodeToString(digest, Base64.NO_WRAP);
        }

        String request(String action, String field, String value) throws Exception {
            Uri.Builder url = Uri.parse(server).buildUpon().appendPath("player_api.php")
                    .appendQueryParameter("username", user).appendQueryParameter("password", password);
            if (!action.isEmpty()) url.appendQueryParameter("action", action);
            if (!value.isEmpty()) url.appendQueryParameter(field, value);
            HttpURLConnection connection = (HttpURLConnection) new URL(url.build().toString()).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(20000);
            try {
                int status = connection.getResponseCode();
                if (status == 401 || status == 403) throw new ProviderError("El proveedor rechazó el acceso (" + status + ").");
                if (status != 200) throw new ProviderError("El servidor respondió con HTTP " + status + ".");
                try (Reader input = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                    StringBuilder text = new StringBuilder();
                    char[] buffer = new char[8192];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        if (text.length() + read > 25000000) throw new ProviderError("El catálogo es demasiado grande. Elige una categoría.");
                        text.append(buffer, 0, read);
                    }
                    return text.toString();
                }
            } finally {
                connection.disconnect();
            }
        }

        Uri stream(Item item) {
            String extension = item.kind.equals("live") ? "m3u8" : item.extension;
            if ("null".equals(extension) || !extension.matches("[A-Za-z0-9]{1,8}")) extension = "mp4";
            String path = item.kind.equals("episode") ? "series" : item.kind;
            return Uri.parse(server).buildUpon().appendPath(path).appendPath(user)
                    .appendPath(password).appendPath(item.id + "." + extension).build();
        }

        Uri liveStream(Item item, String format) {
            return Uri.parse(server).buildUpon().appendPath("live").appendPath(user)
                    .appendPath(password).appendPath(item.id + (format.isEmpty() ? "" : "." + format)).build();
        }

        Uri resolveLive(Item item, String format) throws Exception {
            Uri origin = liveStream(item, format);
            URI originUri = new URI(origin.toString());
            HttpURLConnection connection = (HttpURLConnection) originUri.toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            try {
                int status = connection.getResponseCode();
                if (status >= 200 && status < 300) return origin;
                String location = connection.getHeaderField("Location");
                if (status < 300 || status >= 400 || location == null)
                    throw new ProviderError("El servidor de video respondió con HTTP " + status + ".");
                URI target = originUri.resolve(location);
                boolean https = "https".equalsIgnoreCase(target.getScheme());
                boolean providerVideo = "http".equalsIgnoreCase(target.getScheme()) && target.getPort() == 25461;
                if ((!https && !providerVideo) || target.getHost() == null || target.getUserInfo() != null)
                    throw new ProviderError("El proveedor devolvió una dirección de video incompatible.");
                return Uri.parse(target.toString());
            } finally {
                connection.disconnect();
            }
        }
    }

    private static final class Item {
        final String kind, id, title, extension, seriesId, seriesTitle;
        final String cover, plot;
        final int episode;

        Item(String kind, String id, String title, String extension, String seriesId, String seriesTitle, int episode) {
            this(kind, id, title, extension, seriesId, seriesTitle, episode, "", "");
        }

        Item(String kind, String id, String title, String extension, String seriesId, String seriesTitle,
             int episode, String cover, String plot) {
            this.kind = kind;
            this.id = id;
            this.title = title;
            this.extension = extension;
            this.seriesId = seriesId;
            this.seriesTitle = seriesTitle;
            this.episode = episode;
            this.cover = cover;
            this.plot = plot;
        }

        JSONObject write() throws JSONException {
            return new JSONObject().put("kind", kind).put("id", id).put("title", title).put("extension", extension)
                    .put("seriesId", seriesId).put("seriesTitle", seriesTitle).put("episode", episode)
                    .put("cover", cover).put("plot", plot);
        }

        static Item read(JSONObject entry) {
            return new Item(entry.optString("kind"), entry.optString("id"), entry.optString("title"),
                    entry.optString("extension"), entry.optString("seriesId"), entry.optString("seriesTitle"),
                    entry.optInt("episode"), entry.optString("cover"), entry.optString("plot"));
        }
    }
}
