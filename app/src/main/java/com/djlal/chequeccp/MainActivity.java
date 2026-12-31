package com.djlal.chequeccp;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** تعبئة الصك البريدي CCP فقط — الكتابة تظهر فوق صورة الصك الأصفر في المعاينة. */
public class MainActivity extends Activity {
    static final int COL_BG = 0xFFF6F1E7, COL_TEAL = 0xFF0E5A4D, COL_TEAL_D = 0xFF093F35;
    static final int COL_AMBER = 0xFFB97A12, COL_TEXT = 0xFF1D2A26, COL_CARD = 0xFFFFFFFF;
    static final int COL_WARN_BG = 0xFFFFF3D6, COL_MUTED = 0xFF5A6B64;
    static final int COL_INK = 0xFF0B3D91; // blue ink over the yellow cheque image
    // design space = cropped specimen image size
    static final float IMG_W = 1438f, IMG_H = 601f;

    Typeface font;
    Bitmap chequeImage;
    SharedPreferences prefs;
    boolean french = false;
    boolean centimeMode = false; // amount typed in centimes instead of dinars

    Button langAr, langFr, btnDinar, btnCentime;
    TextView tvAmountLabel;
    EditText etBeneficiary, etAmount, etPlace, etDate;
    TextView tvWordsAr, tvWordsFr, tvAmountHint, tvCentimeWords;
    PaperView paperView;

    static class PaperData {
        boolean french;
        String beneficiary = "", amountText = "", words = "", place = "", date = "";
    }

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("cheque_ccp", MODE_PRIVATE);
        try { font = Typeface.createFromAsset(getAssets(), "fonts/ScheherazadeNew-Medium.ttf"); }
        catch (Exception e) { font = Typeface.DEFAULT; }
        try {
            InputStream in = getAssets().open("postal_cheque.png");
            chequeImage = BitmapFactory.decodeStream(in);
            in.close();
        } catch (Exception e) { chequeImage = null; }
        french = prefs.getBoolean("french", false);
        centimeMode = prefs.getBoolean("centimeMode", false);
        // 1.7/1.8: removed sections; drop their old saved keys. Calibration
        // offsets go too, so printing matches the preview exactly.
        prefs.edit().remove("printAccountAlso").remove("account").remove("key")
            .remove("holder").remove("address").remove("payable")
            .remove("beneficiaries").remove("dxCcp").remove("dyCcp").apply();
        buildUi();
        restoreFields();
        refreshAll();
        maybeCheckUpdates();
    }

    @Override protected void onPause() { super.onPause(); saveFields(); }

    // ---------- UI ----------
    GradientDrawable roundBg(int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1.5f), stroke);
        return g;
    }

    // Isolate a number/Latin run so RTL text cannot reverse its groups
    // (45200 must show as "45 200,00", not "200,00 45").
    static String ltr(String text) { return "\u2066" + text + "\u2069"; }

    TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text); t.setTypeface(font); t.setTextSize(19);
        t.setTextColor(COL_TEAL_D); t.setPadding(0, dp(10), 0, dp(3));
        return t;
    }

    EditText field(String hint, int inputType, boolean ltr) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setTypeface(font); e.setTextSize(21);
        e.setTextColor(COL_TEXT); e.setHintTextColor(0xFF9AA79F);
        e.setBackground(roundBg(COL_CARD, 0xFFC9D4CC, 10));
        e.setPadding(dp(14), dp(8), dp(14), dp(8));
        e.setMinHeight(dp(56)); e.setIncludeFontPadding(false);
        e.setInputType(inputType);
        if (ltr) { e.setGravity(Gravity.CENTER); e.setTextDirection(View.TEXT_DIRECTION_LTR); }
        else e.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        e.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    Button bigButton(String text, int fill, int textColor) {
        Button b = new Button(this);
        b.setText(text); b.setTypeface(font); b.setTextSize(20);
        b.setTextColor(textColor); b.setAllCaps(false);
        b.setBackground(roundBg(fill, fill == COL_CARD ? 0xFFC9D4CC : 0, 12));
        b.setMinHeight(dp(58)); b.setIncludeFontPadding(false);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        return b;
    }

    LinearLayout rowOf(View a, View b, int gapDp) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pa = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        pa.setMarginEnd(dp(gapDp)); a.setLayoutParams(pa);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(a); r.addView(b);
        return r;
    }

    TextView cardText(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text); t.setTypeface(font); t.setTextSize(size); t.setTextColor(color);
        t.setIncludeFontPadding(false); t.setLineSpacing(0, 1.15f);
        return t;
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COL_BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(14), dp(16), dp(20));
        scroll.addView(col);
        root.addView(scroll);

        col.addView(label("اسم المستفيد (لأمر)"));
        etBeneficiary = field("مثال: محمد بن أحمد", InputType.TYPE_CLASS_TEXT, false);
        col.addView(etBeneficiary);

        tvAmountLabel = label("المبلغ بالأرقام (دينار جزائري)");
        col.addView(tvAmountLabel);
        btnDinar = bigButton("بالدينار", COL_TEAL, Color.WHITE);
        btnCentime = bigButton("بالسنتيم", COL_CARD, COL_TEAL_D);
        col.addView(rowOf(btnDinar, btnCentime, 12));
        btnDinar.setOnClickListener(v -> setCentimeMode(false));
        btnCentime.setOnClickListener(v -> setCentimeMode(true));
        etAmount = field("مثال: 1500,50", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, true);
        etAmount.setTextSize(26);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(10); etAmount.setLayoutParams(alp);
        col.addView(etAmount);
        tvAmountHint = cardText("", 16, COL_AMBER);
        col.addView(tvAmountHint);
        tvCentimeWords = cardText("", 19, COL_AMBER);
        tvCentimeWords.setVisibility(View.GONE);
        col.addView(tvCentimeWords);

        LinearLayout wordsCard = new LinearLayout(this);
        wordsCard.setOrientation(LinearLayout.VERTICAL);
        wordsCard.setBackground(roundBg(0xFFEFF6F1, 0xFFBFD8CC, 12));
        wordsCard.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(8); wordsCard.setLayoutParams(wlp);
        wordsCard.addView(cardText("المبلغ بالحروف — بالعربية:", 17, COL_MUTED));
        tvWordsAr = cardText("—", 22, COL_TEAL_D);
        wordsCard.addView(tvWordsAr);
        TextView frLabel = cardText("المبلغ بالحروف — بالفرنسية:", 17, COL_MUTED);
        frLabel.setPadding(0, dp(8), 0, 0);
        wordsCard.addView(frLabel);
        tvWordsFr = cardText("—", 20, COL_TEAL_D);
        tvWordsFr.setTextDirection(View.TEXT_DIRECTION_LTR);
        tvWordsFr.setGravity(Gravity.LEFT);
        wordsCard.addView(tvWordsFr);
        col.addView(wordsCard);

        col.addView(label("لغة الطباعة على الصك"));
        langAr = bigButton("العربية", COL_TEAL, Color.WHITE);
        langFr = bigButton("Français", COL_CARD, COL_TEAL_D);
        col.addView(rowOf(langAr, langFr, 12));
        langAr.setOnClickListener(v -> { french = false; refreshAll(); });
        langFr.setOnClickListener(v -> { french = true; refreshAll(); });

        col.addView(label("المكان (في)"));
        etPlace = field("مثال: بسكرة", InputType.TYPE_CLASS_TEXT, false);
        col.addView(etPlace);
        col.addView(label("التاريخ"));
        etDate = field("يوم/شهر/سنة", InputType.TYPE_CLASS_TEXT, true);
        Button btnDate = bigButton("اختيار التاريخ", COL_CARD, COL_TEAL_D);
        LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        dlp.setMarginEnd(dp(12)); etDate.setLayoutParams(dlp);
        btnDate.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        dateRow.addView(etDate); dateRow.addView(btnDate);
        col.addView(dateRow);
        btnDate.setOnClickListener(v -> pickDate());

        // preview over the yellow image, wide but with a clear 8dp margin each side
        // (column padding is 16dp; -8dp margins leave 8dp, edges never clipped)
        col.addView(label("معاينة الصك — كتابتك بالأزرق فوق الصورة الصفراء (اضغط الصورة لتكبيرها)"));
        paperView = new PaperView(this);
        LinearLayout.LayoutParams pvlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pvlp.leftMargin = -dp(8); pvlp.rightMargin = -dp(8);
        paperView.setLayoutParams(pvlp);
        paperView.setOnClickListener(v -> showPreviewZoom());
        col.addView(paperView);
        TextView sigNote = cardText("الصورة نموذج صك بريدي للمعاينة فقط. موضع التوقيع يبقى فارغًا لتوقّع بيدك، ولا كتابة في المساحة البيضاء أسفل الصك.", 16, COL_MUTED);
        sigNote.setGravity(Gravity.CENTER); sigNote.setPadding(0, dp(4), 0, 0);
        col.addView(sigNote);
        TextView printNote = cardText("«طباعة على الصك الأصلي» تطبع كتابتك فقط دون الصورة، حتى لا تُطبع الصورة فوق صكك الحقيقي. «ورقة كاملة» وPDF يطبعان الصورة الصفراء وكتابتك فوقها.", 17, COL_TEAL_D);
        printNote.setBackground(roundBg(0xFFEFF6F1, 0xFFBFD8CC, 12));
        printNote.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams pnlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pnlp.topMargin = dp(10); printNote.setLayoutParams(pnlp);
        col.addView(printNote);

        Button btnFull = bigButton("طباعة ورقة كاملة (الصورة + الكتابة)", COL_CARD, COL_TEAL_D);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(14); btnFull.setLayoutParams(flp);
        col.addView(btnFull);
        btnFull.setOnClickListener(v -> { if (validate()) printPaper(true); });

        // fixed bottom bar
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setBackgroundColor(0xFFEFF6F1);
        bottom.setPadding(dp(16), dp(10), dp(16), dp(12));
        Button btnPrintOrig = bigButton("طباعة على الصك الأصلي", COL_TEAL, Color.WHITE);
        Button btnPdf = bigButton("حفظ PDF", 0xFF8A5A10, Color.WHITE);
        LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f);
        bp1.setMarginEnd(dp(12)); btnPrintOrig.setLayoutParams(bp1);
        btnPdf.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bottom.addView(btnPrintOrig); bottom.addView(btnPdf);
        root.addView(bottom);
        btnPrintOrig.setOnClickListener(v -> confirmPrintOriginal());
        btnPdf.setOnClickListener(v -> { if (validate()) savePdf(); });

        setContentView(root);

        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { refreshWordsAndPreview(); }
        };
        for (EditText e : new EditText[]{etBeneficiary, etAmount, etPlace, etDate})
            e.addTextChangedListener(watcher);
    }

    // ---------- state (same preference keys as 1.0 CCP, so saved data survives) ----------
    void restoreFields() {
        etBeneficiary.setText(prefs.getString("beneficiary", ""));
        etAmount.setText(prefs.getString("amount", ""));
        etPlace.setText(prefs.getString("place", ""));
        String today = new SimpleDateFormat("dd/MM/yyyy", Locale.FRENCH).format(new Date());
        etDate.setText(prefs.getString("date", today));
    }

    void saveFields() {
        if (prefs == null || etBeneficiary == null) return;
        prefs.edit()
            .putBoolean("french", french)
            .putBoolean("centimeMode", centimeMode)
            .putString("beneficiary", txt(etBeneficiary)).putString("amount", txt(etAmount))
            .putString("place", txt(etPlace)).putString("date", txt(etDate))
            .apply();
    }

    static String txt(EditText e) { return e == null ? "" : e.getText().toString().trim(); }

    void styleToggle(Button b, boolean selected) {
        b.setBackground(roundBg(selected ? COL_TEAL : COL_CARD, selected ? 0 : 0xFFC9D4CC, 12));
        b.setTextColor(selected ? Color.WHITE : COL_TEAL_D);
    }

    void setCentimeMode(boolean centime) {
        if (centime == centimeMode) { refreshAll(); return; }
        BigDecimal v = amountValue(); // real amount in dinars, before switching
        centimeMode = centime;
        if (v != null) {
            // convert the typed value so the real amount does not change
            etAmount.setText(centime
                ? v.movePointRight(2).setScale(0, java.math.RoundingMode.UNNECESSARY).toPlainString()
                : AmountWords.formatNumber(v));
        }
        refreshAll();
    }

    void refreshAll() {
        styleToggle(btnDinar, !centimeMode);
        styleToggle(btnCentime, centimeMode);
        tvAmountLabel.setText(centimeMode ? "المبلغ بالسنتيم" : "المبلغ بالأرقام (دينار جزائري)");
        etAmount.setHint(centimeMode ? "مثال: 150000" : "مثال: 1500,50");
        styleToggle(langAr, !french);
        styleToggle(langFr, french);
        refreshWordsAndPreview();
        saveFields();
    }

    BigDecimal amountValue() {
        return centimeMode ? AmountWords.parseCentimes(txt(etAmount))
                           : AmountWords.parse(txt(etAmount));
    }

    void refreshWordsAndPreview() {
        BigDecimal v = amountValue();
        boolean showCentimeWords = centimeMode && v != null
            && v.compareTo(AmountWords.MAX) <= 0 && !txt(etAmount).isEmpty();
        tvCentimeWords.setVisibility(showCentimeWords ? View.VISIBLE : View.GONE);
        if (showCentimeWords)
            tvCentimeWords.setText(AmountWords.centimesToArabic(
                v.movePointRight(2).longValue()));
        if (txt(etAmount).isEmpty()) {
            tvWordsAr.setText("—"); tvWordsFr.setText("—"); tvAmountHint.setText("");
        } else if (v == null) {
            tvWordsAr.setText("—"); tvWordsFr.setText("—");
            tvAmountHint.setText("المبلغ غير صحيح: اكتبه أرقامًا مثل " + ltr(centimeMode ? "150000" : "1500,50"));
        } else if (v.compareTo(AmountWords.MAX) > 0) {
            tvWordsAr.setText("—"); tvWordsFr.setText("—");
            tvAmountHint.setText("المبلغ أكبر من الحد الأقصى للبرنامج (" + ltr("999 999 999 999,99") + ")");
        } else {
            tvWordsAr.setText(AmountWords.toArabic(v));
            tvWordsFr.setText(AmountWords.toFrench(v));
            tvAmountHint.setText(centimeMode
                ? ltr(AmountWords.formatCentimes(v)) + " سنتيم = " + ltr(AmountWords.formatNumber(v)) + " دج"
                : "بالأرقام: " + ltr(AmountWords.formatNumber(v)) + " دج");
        }
        if (paperView != null) paperView.setData(currentData());
    }

    PaperData currentData() {
        PaperData d = new PaperData();
        d.french = french;
        d.beneficiary = txt(etBeneficiary);
        BigDecimal v = amountValue();
        if (v != null && v.compareTo(AmountWords.MAX) <= 0) {
            d.amountText = AmountWords.formatNumber(v);
            d.words = french ? AmountWords.toFrench(v) : AmountWords.toArabic(v);
        }
        d.place = txt(etPlace); d.date = txt(etDate);
        return d;
    }

    boolean validate() {
        BigDecimal v = amountValue();
        String err = null;
        if (txt(etBeneficiary).isEmpty()) err = "اكتب اسم المستفيد أولًا.";
        else if (v == null) err = "اكتب المبلغ بالأرقام بصورة صحيحة، مثل " + ltr(centimeMode ? "150000" : "1500,50") + ".";
        else if (v.signum() <= 0) err = "المبلغ يجب أن يكون أكبر من صفر.";
        else if (v.compareTo(AmountWords.MAX) > 0) err = "المبلغ أكبر من الحد الأقصى للبرنامج.";
        if (err != null) {
            new AlertDialog.Builder(this).setTitle("ينقص شيء").setMessage(err)
                .setPositiveButton("حسنًا", null).show();
            return false;
        }
        return true;
    }

    void confirmPrintOriginal() {
        if (!validate()) return;
        PaperData d = currentData();
        String msg = "ستُطبع كتابتك فقط، دون صورة الصك.\n\n"
            + "المستفيد: " + d.beneficiary + "\n"
            + "المبلغ بالأرقام: " + ltr(d.amountText) + " دج\n"
            + "المبلغ بالحروف: " + d.words;
        new AlertDialog.Builder(this).setTitle("مراجعة قبل الطباعة على الصك الأصلي")
            .setMessage(msg)
            .setPositiveButton("طباعة", (dlg, w) -> printPaper(false))
            .setNegativeButton("إلغاء", null).show();
    }

    void pickDate() {
        Calendar cal = Calendar.getInstance();
        try {
            Date parsed = new SimpleDateFormat("dd/MM/yyyy", Locale.FRENCH).parse(txt(etDate));
            if (parsed != null) cal.setTime(parsed);
        } catch (Exception ignored) {}
        new DatePickerDialog(this, (view, y, m, day) -> {
            etDate.setText(String.format(Locale.FRENCH, "%02d/%02d/%04d", day, m + 1, y));
            refreshWordsAndPreview();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** Tap on the preview: the cheque rotated to fill the screen, tap again to close. */
    void showPreviewZoom() {
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(COL_BG);
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        // Rotated 90 degrees, the view's visual size is (height x width), so
        // keep a clear 16dp margin on every side: visual height w <= sh-2m
        // and visual width w*IMG_H/IMG_W <= sw-2m. Nothing is clipped.
        int m = dp(16);
        int w = Math.min(sh - 2 * m, Math.round((sw - 2 * m) * IMG_W / IMG_H));
        PaperView big = new PaperView(this);
        big.setData(currentData());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            w, Math.round(w * IMG_H / IMG_W), Gravity.CENTER);
        big.setLayoutParams(lp);
        big.setRotation(90);
        frame.addView(big);
        frame.setOnClickListener(v -> dlg.dismiss());
        dlg.setContentView(frame);
        Window win = dlg.getWindow();
        if (win != null) win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                                      ViewGroup.LayoutParams.MATCH_PARENT);
        dlg.show();
    }

    // ---------- drawing over the yellow specimen image (coords in image pixels) ----------
    class PaperView extends View {
        PaperData data;
        PaperView(Context c) {
            super(c);
            setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        void setData(PaperData d) { data = d; invalidate(); }
        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            setMeasuredDimension(w, Math.round(w * IMG_H / IMG_W));
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (data == null) data = currentData();
            drawPaper(canvas, 0, 0, getWidth(), getHeight(), true, true, data, font, chequeImage);
        }
    }

    static Paint paint(int color, float size, Typeface font, Paint.Align align, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color); p.setTextSize(size); p.setTypeface(font);
        p.setTextAlign(align);
        if (bold) p.setFakeBoldText(true);
        return p;
    }

    static float fitSize(String text, float maxW, float start, Typeface font, boolean bold) {
        Paint p = paint(Color.BLACK, start, font, Paint.Align.LEFT, bold);
        float size = start;
        while (size > 8 && p.measureText(text) > maxW) { size -= 1; p.setTextSize(size); }
        return size;
    }

    static List<String> wrap(String text, float maxW, float size, Typeface font) {
        Paint p = paint(Color.BLACK, size, font, Paint.Align.LEFT, false);
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String trial = cur.length() == 0 ? word : cur + " " + word;
            if (p.measureText(trial) > maxW && cur.length() > 0) {
                lines.add(cur.toString()); cur = new StringBuilder(word);
            } else cur = new StringBuilder(trial);
        }
        if (cur.length() > 0) lines.add(cur.toString());
        return lines;
    }

    /**
     * full=true: yellow specimen image + blue writing over it (preview, full sheet, PDF).
     * full=false: blue writing only, at the same positions, for the original cheque.
     */
    static void drawPaper(Canvas c, float x, float y, float w, float h,
                          boolean full, boolean preview, PaperData d, Typeface font, Bitmap image) {
        float s = w / IMG_W;
        c.save(); c.translate(x, y); c.scale(s, s);
        if (full) {
            if (image != null) {
                c.drawBitmap(image, null, new RectF(0, 0, IMG_W, IMG_H), null);
            } else {
                Paint bg = new Paint(); bg.setColor(0xFFEFE3BC);
                c.drawRect(0, 0, IMG_W, IMG_H, bg);
            }
        }
        int ink = COL_INK;
        // Coordinates measured on the high-quality specimen (1438x601):
        // DA box x1101..1358 y25..84; words line y153 (segment x372..1069,
        // printed Arabic starts ~x1097); beneficiary line y257 (لأمر ~x1269);
        // place/date line y302 (date segment x898..1093, place x1135..1320).
        // Baselines sit on the printed lines, as the user settled in 1.5.
        // amount in figures, centred inside the DA box (top right)
        if (!d.amountText.isEmpty())
            c.drawText(d.amountText, 1230, 72,
                paint(ink, fitSize(d.amountText, 240, 48, font, true), font, Paint.Align.CENTER, true));
        // amount in words, on the "Payez, contre ce chèque" line,
        // bounded by the printed words on both sides: writing stays in 390..1040.
        if (!d.words.isEmpty()) {
            float size = 44;
            List<String> lines = wrap(d.words, 650, size, font);
            while (lines.size() > 2 && size > 27) { size -= 1; lines = wrap(d.words, 650, size, font); }
            Paint.Align a = d.french ? Paint.Align.LEFT : Paint.Align.RIGHT;
            float tx = d.french ? 390 : 1040;
            if (lines.size() == 1) {
                float fit = fitSize(lines.get(0), 650, size, font, false);
                c.drawText(lines.get(0), tx, 153, paint(ink, fit, font, a, false));
            } else {
                c.drawText(lines.get(0), tx, 147, paint(ink, size, font, a, false));
                c.drawText(lines.get(1), tx, 147 + size + 12, paint(ink, size, font, a, false));
            }
        }
        // beneficiary, on the "A l'ordre de / لأمر" line, ending before لأمر
        if (!d.beneficiary.isEmpty()) {
            Paint.Align a = d.french ? Paint.Align.LEFT : Paint.Align.RIGHT;
            c.drawText(d.beneficiary, d.french ? 240 : 1240, 257,
                paint(ink, fitSize(d.beneficiary, 990, 42, font, false), font, a, false));
        }
        // place and date on their own line segments, never over "Le" or "في"
        if (!d.place.isEmpty())
            c.drawText(d.place, 1227, 302,
                paint(ink, fitSize(d.place, 170, 40, font, false), font, Paint.Align.CENTER, false));
        if (!d.date.isEmpty())
            c.drawText(d.date, 995, 302,
                paint(ink, fitSize(d.date, 180, 36, font, false), font, Paint.Align.CENTER, false));
        // signature space stays empty; preview only marks it
        if (preview) {
            Paint sig = new Paint(Paint.ANTI_ALIAS_FLAG);
            sig.setStyle(Paint.Style.STROKE); sig.setStrokeWidth(3.2f); sig.setColor(0xFF7A6A45);
            sig.setPathEffect(new DashPathEffect(new float[]{14, 10}, 0));
            // ends well above the printed white-zone warning (~y492)
            c.drawRoundRect(new RectF(980, 340, 1345, 478), 16, 16, sig);
            c.drawText("التوقيع بيدك", 1162, 425, paint(0xFF7A6A45, 38, font, Paint.Align.CENTER, false));
        }
        c.restore();
    }

    // ---------- printing & PDF ----------
    void drawOnA4Landscape(Canvas c, int pageW, int pageH, boolean full, PaperData d) {
        float mm = pageW / 297f;
        float paperWmm = 190f;
        float paperHmm = paperWmm * IMG_H / IMG_W;
        float x = 10f * mm, y = 15f * mm;
        drawPaper(c, x, y, paperWmm * mm, paperHmm * mm, full, false, d, font, chequeImage);
    }

    class PaperAdapter extends PrintDocumentAdapter {
        final boolean full;
        final PaperData data;
        PaperAdapter(boolean full, PaperData data) {
            this.full = full; this.data = data;
        }
        @Override public void onLayout(PrintAttributes oldA, PrintAttributes newA,
                                       CancellationSignal signal, LayoutResultCallback cb, Bundle extras) {
            PrintDocumentInfo info = new PrintDocumentInfo.Builder("تعبئة الصك البريدي")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build();
            cb.onLayoutFinished(info, true);
        }
        @Override public void onWrite(PageRange[] pages, ParcelFileDescriptor dest,
                                      CancellationSignal signal, WriteResultCallback cb) {
            try {
                PrintAttributes attrs = new PrintAttributes.Builder()
                    .setMediaSize(new PrintAttributes.MediaSize("A4L", "A4 أفقي", 11693, 8268))
                    .setResolution(new PrintAttributes.Resolution("r", "r", 300, 300))
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS).build();
                android.print.pdf.PrintedPdfDocument doc =
                    new android.print.pdf.PrintedPdfDocument(MainActivity.this, attrs);
                PdfDocument.Page page = doc.startPage(0);
                Canvas canvas = page.getCanvas();
                drawOnA4Landscape(canvas, canvas.getWidth(), canvas.getHeight(), full, data);
                doc.finishPage(page);
                OutputStream out = new FileOutputStream(dest.getFileDescriptor());
                doc.writeTo(out); out.flush();
                doc.close();
                cb.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            } catch (Exception e) {
                cb.onWriteFailed("تعذرت الطباعة: " + e.getMessage());
            }
        }
    }

    void startPrint(PaperAdapter adapter, String jobName) {
        try {
            PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
            PrintAttributes attrs = new PrintAttributes.Builder()
                .setMediaSize(new PrintAttributes.MediaSize("A4L", "A4 أفقي", 11693, 8268))
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS).build();
            pm.print(jobName, adapter, attrs);
        } catch (Exception e) {
            Toast.makeText(this, "تعذر فتح الطباعة على هذا الهاتف", Toast.LENGTH_LONG).show();
        }
    }

    void printPaper(boolean full) {
        startPrint(new PaperAdapter(full, currentData()),
            full ? "صك بريدي — ورقة كاملة" : "تعبئة على الصك الأصلي");
    }

    void savePdf() {
        try {
            PaperData d = currentData();
            PdfDocument doc = new PdfDocument();
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(842, 595, 1).create();
            PdfDocument.Page page = doc.startPage(info);
            drawOnA4Landscape(page.getCanvas(), 842, 595, true, d);
            doc.finishPage(page);
            String name = "Cheque-Postal-"
                + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.FRENCH).format(new Date()) + ".pdf";
            String where;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                cv.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) throw new Exception("no uri");
                OutputStream out = getContentResolver().openOutputStream(uri);
                doc.writeTo(out); out.close();
                where = "مجلد التنزيلات Downloads باسم " + name;
            } else {
                File dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (dir != null && !dir.exists()) dir.mkdirs();
                File f = new File(dir, name);
                OutputStream out = new FileOutputStream(f);
                doc.writeTo(out); out.close();
                where = f.getAbsolutePath();
            }
            doc.close();
            new AlertDialog.Builder(this).setTitle("حُفظ PDF")
                .setMessage("حُفظ الصك الكامل (الصورة والكتابة فوقها) في: " + ltr(where))
                .setPositiveButton("حسنًا", null).show();
        } catch (Exception e) {
            Toast.makeText(this, "تعذر حفظ PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ---------- التحديث من الداخل (2.0): فحص update.json عند كل فتح ----------
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private boolean updateCheckedThisOpen = false;
    private AlertDialog updateDialog, dlDialog;
    private TextView dlPercent, dlSize;
    private ProgressBar dlBar;
    private UpdateDownloader.CancelFlag dlCancel;

    private int currentVersionCode() {
        try {
            android.content.pm.PackageInfo pi =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28
                    ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Throwable e) { return 0; }
    }

    private void maybeCheckUpdates() {
        if (updateCheckedThisOpen) return;
        updateCheckedThisOpen = true;
        new Thread(() -> {
            final UpdateChecker.Info info = UpdateChecker.fetch();
            if (UpdateChecker.isNewer(info, currentVersionCode()))
                uiHandler.post(() -> showUpdateCard(info));
        }).start();
    }

    private void showUpdateCard(final UpdateChecker.Info info) {
        if (isFinishing() || isDestroyed()) return;
        if (updateDialog != null && updateDialog.isShowing()) return;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setBackground(roundBg(COL_CARD, COL_AMBER, 22));
        c.setPadding(dp(20), dp(16), dp(20), dp(16));
        TextView t = cardText("توجد نسخة جديدة", 27, COL_TEAL_D);
        t.setGravity(Gravity.CENTER); c.addView(t);
        TextView v = cardText("النسخة " + info.versionName, 20, COL_AMBER);
        v.setGravity(Gravity.CENTER); c.addView(v);
        if (!info.notes.isEmpty()) {
            TextView n = cardText(info.notes, 19, COL_TEXT);
            ScrollView notesScroll = new ScrollView(this);
            notesScroll.addView(n);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    info.notes.length() > 140 ? dp(150)
                            : ViewGroup.LayoutParams.WRAP_CONTENT);
            np.setMargins(0, dp(8), 0, dp(4));
            c.addView(notesScroll, np);
        }
        TextView keep = cardText("تبقى آخر قيمك كما هي.", 17, COL_MUTED);
        keep.setGravity(Gravity.CENTER); c.addView(keep);
        Button now = bigButton("حدّث الآن", COL_TEAL, Color.WHITE);
        Button later = bigButton("لاحقًا", COL_CARD, COL_TEAL_D);
        now.setOnClickListener(x -> {
            if (updateDialog != null) updateDialog.dismiss();
            startUpdateDownload(info);
        });
        later.setOnClickListener(x -> {
            if (updateDialog != null) updateDialog.dismiss();
        });
        LinearLayout row = rowOf(now, later, 12);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.setMargins(0, dp(14), 0, 0);
        c.addView(row, rp);
        updateDialog = new AlertDialog.Builder(this).setView(c).create();
        updateDialog.show();
        if (updateDialog.getWindow() != null) {
            updateDialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            updateDialog.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void startUpdateDownload(final UpdateChecker.Info info) {
        if (dlDialog != null && dlDialog.isShowing()) return;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setBackground(roundBg(COL_CARD, COL_AMBER, 22));
        c.setPadding(dp(20), dp(16), dp(20), dp(16));
        TextView t = cardText("جارٍ تنزيل النسخة الجديدة " + info.versionName, 22, COL_TEAL_D);
        t.setGravity(Gravity.CENTER); c.addView(t);
        dlPercent = cardText("0%", 38, COL_AMBER);
        dlPercent.setGravity(Gravity.CENTER); c.addView(dlPercent);
        dlBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        dlBar.setMax(1000); dlBar.setProgress(0);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(14));
        bp.setMargins(0, dp(8), 0, dp(8));
        c.addView(dlBar, bp);
        dlSize = cardText(UpdateDownloader.formatProgress(0, info.apkSize), 17, COL_MUTED);
        dlSize.setGravity(Gravity.CENTER); c.addView(dlSize);
        Button stop = bigButton("إيقاف التنزيل", COL_CARD, COL_TEAL_D);
        stop.setOnClickListener(x -> { if (dlCancel != null) dlCancel.cancel(); });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(0, dp(14), 0, 0);
        c.addView(stop, sp);
        dlDialog = new AlertDialog.Builder(this).setView(c).create();
        dlDialog.setCancelable(false);
        dlDialog.setCanceledOnTouchOutside(false);
        dlDialog.show();
        if (dlDialog.getWindow() != null) {
            dlDialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            dlDialog.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        File dir = UpdateFileProvider.updatesDir(this);
        final File dest = new File(dir, "update-" + info.versionCode + ".apk");
        final File part = new File(dir, "update-" + info.versionCode + ".apk.part");
        dlCancel = new UpdateDownloader.CancelFlag();
        final UpdateDownloader.CancelFlag cancel = dlCancel;
        new Thread(() -> {
            final UpdateDownloader.Result result = UpdateDownloader.download(
                    info.apkUrl, part, dest, info.apkSize, info.apkSha256,
                    (d, total) -> uiHandler.post(() -> {
                        int pct = UpdateDownloader.percent(d, total);
                        if (dlPercent != null) dlPercent.setText(pct + "%");
                        if (dlBar != null) dlBar.setProgress(pct * 10);
                        if (dlSize != null)
                            dlSize.setText(UpdateDownloader.formatProgress(d, total));
                    }), cancel);
            uiHandler.post(() -> {
                if (dlDialog != null) dlDialog.dismiss();
                if (isFinishing() || isDestroyed()) return;
                if (result.ok()) installUpdate(dest);
                else if (result.status == UpdateDownloader.Status.CANCELLED)
                    Toast.makeText(this, "أُوقف التنزيل، وسيُستأنف من حيث توقف إن حاولت مرة أخرى",
                            Toast.LENGTH_LONG).show();
                else
                    Toast.makeText(this, "تعذّر تنزيل النسخة الجديدة؛ تحقق من الإنترنت وحاول مرة أخرى",
                            Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void installUpdate(File file) {
        try {
            if (Build.VERSION.SDK_INT >= 26
                    && !getPackageManager().canRequestPackageInstalls()) {
                Toast.makeText(this, "اسمح للبرنامج بتثبيت النسخ الجديدة ثم اضغط «حدّث الآن» مرة أخرى",
                        Toast.LENGTH_LONG).show();
                startActivity(new Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
                return;
            }
            Uri uri = UpdateFileProvider.uriFor(file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, UpdateFileProvider.APK_MIME);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable e) {
            Toast.makeText(this, "تعذّر فتح شاشة التثبيت", Toast.LENGTH_LONG).show();
        }
    }
}
