package com.mihirkumar.dayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/** Standalone, locally saved salary and take-home planning screen. */
public final class SalaryCalculatorActivity extends Activity {
    private static final String PREFS = "dayflow";
    private static final String PREFIX = "salaryCalc.";
    private static final String PROFILES_STORAGE_KEY = PREFIX + "savedProfiles";
    private static final int INK = Color.rgb(24, 55, 46);
    private static final int MUTED = Color.rgb(104, 122, 112);
    private static final int ACCENT = Color.rgb(40, 107, 85);
    private static final int PANEL = Color.rgb(234, 240, 233);
    private static final int LINE = Color.rgb(222, 230, 222);
    private final NumberFormat money = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private android.content.SharedPreferences preferences;
    private LinearLayout resultRows;
    private TextView monthlyTakeHome, monthlyComparison, annualTax, fixedCtc;
    private TextView projectedBase, increaseAmount;
    private final java.util.ArrayList<TextWatcher> watchers = new java.util.ArrayList<>();
    private final java.util.LinkedHashMap<String, EditText> fields = new java.util.LinkedHashMap<>();
    private CheckBox residentIndividual;
    private CheckBox carEngineAbove16L;
    private CheckBox carOperatingCostsPaidByEmployer;
    private CheckBox carChauffeurProvided;
    private CheckBox carUsedWhollyOfficial;
    private TextView carPerquisiteSummary;
    private boolean rendering;

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int background, int stroke, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(radiusDp));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    private String key(String name) { return PREFIX + name; }

    private double stored(String name, double fallback) {
        return Double.longBitsToDouble(preferences.getLong(key(name), Double.doubleToLongBits(fallback)));
    }

    private void save(String name, double value) {
        preferences.edit().putLong(key(name), Double.doubleToLongBits(value)).apply();
    }

    private boolean storedBoolean(String name, boolean fallback) {
        return preferences.getBoolean(key(name), fallback);
    }

    private void saveBoolean(String name, boolean value) {
        preferences.edit().putBoolean(key(name), value).apply();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        money.setMaximumFractionDigits(0);
        Window window = getWindow();
        window.setStatusBarColor(Color.rgb(13, 21, 18));
        window.setNavigationBarColor(Color.WHITE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // Dark status-bar background requires light system icons; keep only the
            // navigation-bar light mode because the navigation area itself is white.
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        buildScreen();
        calculateAndRender();
    }

    private void buildScreen() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        // Android 15 enforces edge-to-edge for targetSdk 35. Keep the status-bar
        // region dark and reserve its height above the toolbar.
        outer.setBackgroundColor(Color.rgb(13, 21, 18));

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(8), dp(4), dp(16), dp(4));
        toolbar.setBackgroundColor(Color.rgb(13, 21, 18));
        TextView back = label("‹", 30, Color.WHITE, false);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Back");
        back.setMinWidth(dp(48));
        back.setMinHeight(dp(48));
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = label("Salary calculator", 17, Color.WHITE, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1f);
        titleLp.leftMargin = dp(6);
        toolbar.addView(title, titleLp);
        outer.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));

        // Keep the one number users need most visible while scrolling through inputs.
        LinearLayout stickySummary = new LinearLayout(this);
        stickySummary.setOrientation(LinearLayout.VERTICAL);
        stickySummary.setPadding(dp(16), dp(8), dp(16), dp(8));
        stickySummary.setBackground(rounded(Color.rgb(23, 40, 32), Color.rgb(54, 91, 70), 0));
        TextView summaryEyebrow = label("ESTIMATED MONTHLY BANK TAKE-HOME AFTER INCREASE", 9, Color.rgb(187, 211, 195), true);
        summaryEyebrow.setLetterSpacing(0.055f);
        stickySummary.addView(summaryEyebrow);
        monthlyTakeHome = label("—", 26, Color.WHITE, true);
        monthlyTakeHome.setPadding(0, dp(2), 0, dp(1));
        stickySummary.addView(monthlyTakeHome);
        monthlyComparison = label("Current take-home —", 10, Color.rgb(196, 211, 201), false);
        stickySummary.addView(monthlyComparison);
        outer.addView(stickySummary, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(true);
        scroll.setBackgroundColor(Color.WHITE);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(13), dp(14), dp(28));
        content.setBackgroundColor(Color.WHITE);

        TextView intro = label("INDIA  ·  NEW TAX REGIME  ·  FY 2026–27", 10, ACCENT, true);
        intro.setLetterSpacing(0.07f);
        content.addView(intro);
        TextView description = label(
                "Enter your current annual base and the percentage increase. The calculator projects your revised base, fixed CTC and monthly bank take-home. Bonus and ESOPs are excluded.",
                12, MUTED, false);
        description.setPadding(0, dp(5), 0, dp(6));
        description.setLineSpacing(dp(2), 1f);
        content.addView(description);

        LinearLayout profiles = card(content, "SAVED CALCULATIONS · CUSTOM DEFAULTS");
        TextView profileHelp = label(
                "Save a complete salary scenario under a name, then reload it whenever you want. Profiles stay on this device.",
                11, MUTED, false);
        profileHelp.setLineSpacing(dp(2), 1f);
        profiles.addView(profileHelp);
        addProfileAction(profiles, "Save current calculation", true, this::promptSaveProfile);
        addProfileAction(profiles, "Load saved calculation", false, this::promptLoadProfile);
        addProfileAction(profiles, "Delete saved calculation", false, this::promptDeleteProfile);

        LinearLayout current = card(content, "CURRENT BASE & INCREMENT");
        addField(current, "annualBase", "Current annual fixed base (₹ / year)", 4000000.0,
                "Enter the base on which your increment will be applied. Employer NPS is already included.");
        addField(current, "baseIncreasePct", "Percentage increase in base (%)", 0.0,
                "For example, enter 10 for a 10% increase. Set 0 to calculate your current take-home.");

        LinearLayout projection = card(content, "PROJECTED BASE AFTER INCREASE");
        projectedBase = outputValue(projection, "Revised annual fixed base");
        increaseAmount = outputValue(projection, "Annual increase amount");

        LinearLayout snapshot = card(content, "PROJECTED PAYROLL SNAPSHOT");
        annualTax = outputValue(snapshot, "Estimated annual income tax after increase");
        fixedCtc = outputValue(snapshot, "Projected fixed CTC · excluding bonus / ESOPs");

        LinearLayout structure = collapsibleCard(content, "PAY STRUCTURE  ·  PF, NPS & GRATUITY", false);
        addField(structure, "basicSharePct", "Basic as % of base", 50.0,
                "Used to calculate employee and employer PF, employer NPS and gratuity.");
        addField(structure, "employerNpsPctOfBasic", "Employer NPS as % of Basic", 14.0,
                "Employer contribution is carved out of base. It is not an additional cash deduction.");
        addField(structure, "employeePfPctOfBasic", "Employee PF as % of Basic", 12.0,
                "Reduces monthly bank credit.");
        addField(structure, "employerPfPctOfBasic", "Employer PF as % of Basic", 12.0,
                "Added to fixed CTC; not deducted again from bank credit.");
        addField(structure, "gratuityPctOfBasic", "Gratuity provision as % of Basic", 4.81,
                "Included in fixed CTC estimate, not monthly bank credit.");

        LinearLayout adjustments = collapsibleCard(content, "REIMBURSEMENTS & PAYROLL DEDUCTIONS", false);
        addField(adjustments, "eligibleReimbursementAnnual",
                "Eligible tax-exempt reimbursements (₹ / year)", 360000.0,
                "Only enter bill-backed amounts payroll confirms as exempt. Assumed to be inside base, not added twice.");
        addField(adjustments, "professionalTaxAnnual", "Professional tax (₹ / year)", 2500.0,
                "Maharashtra estimate; replace with your actual annual deduction.");
        addField(adjustments, "otherPostTaxDeductionsAnnual",
                "Other post-tax payroll deductions (₹ / year)", 0.0,
                "Include loans, insurance or other payroll deductions. Do not include discretionary investments entered below.");

        LinearLayout investments = collapsibleCard(content, "VOLUNTARY POST-TAX INVESTMENTS", false);
        addField(investments, "discretionaryInvestmentMonthly",
                "Monthly discretionary investment / MIP contribution (₹ / month)", 0.0,
                "Your voluntary post-tax contribution, such as Siemens MIP. Deducted from take-home after income tax; it does not reduce taxable income.");

        LinearLayout car = collapsibleCard(content, "CAR LEASE & TAXABLE PERQUISITE", false);
        addField(car, "carLeaseMonthly", "Monthly car lease salary recovery (₹ / month)", 20000.0,
                "The EMI is a cash recovery and a taxable-salary adjustment under this model. It is not the car perquisite.");
        TextView carAssumption = label(
                "Perquisite is calculated automatically under Rule 15 Table II. The default assumes an employer-provided EV, mixed official/personal use, employee-paid running costs and no chauffeur.",
                11, MUTED, false);
        carAssumption.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams assumptionLp = new LinearLayout.LayoutParams(-1, -2);
        assumptionLp.topMargin = dp(6);
        car.addView(carAssumption, assumptionLp);
        carEngineAbove16L = addOption(car, "carEngineAbove16L",
                "Non-EV car with engine above 1.6 litres", false);
        carOperatingCostsPaidByEmployer = addOption(car, "carOperatingCostsPaidByEmployer",
                "Employer pays/reimburses running and maintenance costs", false);
        carChauffeurProvided = addOption(car, "carChauffeurProvided",
                "Employer provides a chauffeur (+₹3,000/month)", false);
        carUsedWhollyOfficial = addOption(car, "carUsedWhollyOfficial",
                "Wholly official use, with required journey records and certificate", false);
        carPerquisiteSummary = label("Calculated taxable perquisite: —", 14, ACCENT, true);
        carPerquisiteSummary.setPadding(0, dp(8), 0, 0);
        car.addView(carPerquisiteSummary);
        TextView perquisiteClarification = label(
                "This perquisite is added to taxable income only. It is not added to salary cash and is not deducted from your bank credit as a separate payment; only the resulting tax changes.",
                10, MUTED, false);
        perquisiteClarification.setPadding(0, dp(4), 0, 0);
        perquisiteClarification.setLineSpacing(dp(2), 1f);
        car.addView(perquisiteClarification);

        LinearLayout taxTreatment = collapsibleCard(content, "TAX STATUS", false);
        residentIndividual = new CheckBox(this);
        residentIndividual.setText("Resident individual (apply rebate and marginal relief)");
        residentIndividual.setTextSize(13);
        residentIndividual.setTextColor(INK);
        residentIndividual.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        residentIndividual.setChecked(storedBoolean("residentIndividual", true));
        taxTreatment.addView(residentIndividual);
        residentIndividual.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) {
                saveBoolean("residentIndividual", checked);
                calculateAndRender();
            }
        });

        resultRows = collapsibleCard(content, "DETAILED ANNUAL BREAKDOWN", false);

        LinearLayout notes = collapsibleCard(content, "ASSUMPTIONS & LIMITS", false);
        TextView caveat = label(
                "Planning estimate for FY 2026–27 using the new-regime slabs, ₹75,000 standard deduction, 4% cess, resident-individual rebate / marginal relief and surcharge marginal relief. Employer NPS is carved out of base and not added again to CTC. Reimbursements are tax-exempt only when payroll confirms eligibility. The car lease EMI and car-use perquisite are modelled separately. Actual payroll treatment, PF ceilings, salary structure and employer policies can change the result; reconcile with your payslip and Form 16.",
                11, MUTED, false);
        caveat.setLineSpacing(dp(3), 1f);
        notes.addView(caveat);

        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        outer.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(outer);

        // The status-bar inset belongs above the toolbar and must not scroll away.
        outer.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? insets.getInsets(WindowInsets.Type.statusBars()).top
                    : insets.getSystemWindowInsetTop();
            view.setPadding(0, top, 0, 0);
            return insets;
        });
        // Keep the last card scrollable above Android's navigation controls.
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            int bottom = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? insets.getInsets(WindowInsets.Type.navigationBars()).bottom
                    : insets.getSystemWindowInsetBottom();
            view.setPadding(0, 0, 0, bottom);
            return insets;
        });
        outer.requestApplyInsets();
        scroll.requestApplyInsets();
    }

    private void addProfileAction(LinearLayout panel, String title, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTextColor(primary ? Color.WHITE : ACCENT);
        button.setMinHeight(dp(44));
        button.setPadding(dp(10), 0, dp(10), 0);
        button.setBackground(rounded(primary ? ACCENT : Color.WHITE, LINE, 9));
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(-1, dp(46));
        buttonLp.topMargin = dp(7);
        panel.addView(button, buttonLp);
        button.setOnClickListener(v -> action.run());
    }

    private JSONObject readSavedProfiles() {
        try {
            return new JSONObject(preferences.getString(PROFILES_STORAGE_KEY, "{}"));
        } catch (JSONException ignored) {
            return new JSONObject();
        }
    }

    private ArrayList<String> savedProfileNames(JSONObject profiles) {
        ArrayList<String> names = new ArrayList<>();
        Iterator<String> keys = profiles.keys();
        while (keys.hasNext()) names.add(keys.next());
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private JSONObject captureCurrentCalculation() throws JSONException {
        JSONObject snapshot = new JSONObject();
        // Capture every numeric input currently shown, including the percentage
        // increase control which is part of the scenario but not the tax model.
        for (Map.Entry<String, EditText> entry : fields.entrySet()) {
            snapshot.put(entry.getKey(), parse(entry.getValue().getText().toString(),
                    stored(entry.getKey(), 0.0)));
        }
        snapshot.put("carEngineAbove16L", carEngineAbove16L != null && carEngineAbove16L.isChecked());
        snapshot.put("carOperatingCostsPaidByEmployer",
                carOperatingCostsPaidByEmployer != null && carOperatingCostsPaidByEmployer.isChecked());
        snapshot.put("carChauffeurProvided", carChauffeurProvided != null && carChauffeurProvided.isChecked());
        snapshot.put("carUsedWhollyOfficial", carUsedWhollyOfficial != null && carUsedWhollyOfficial.isChecked());
        snapshot.put("residentIndividual", residentIndividual != null && residentIndividual.isChecked());
        return snapshot;
    }

    private void promptSaveProfile() {
        EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setTextSize(16);
        nameInput.setHint("e.g. Current job · 10% increment");
        nameInput.setPadding(dp(10), dp(8), dp(10), dp(8));

        new AlertDialog.Builder(this)
                .setTitle("Save calculation")
                .setMessage("Give this complete salary scenario a name.")
                .setView(nameInput)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = nameInput.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "Enter a profile name.", Toast.LENGTH_SHORT).show();
                    } else if (name.length() > 48) {
                        Toast.makeText(this, "Use a name of 48 characters or fewer.", Toast.LENGTH_SHORT).show();
                    } else {
                        JSONObject profiles = readSavedProfiles();
                        if (profiles.has(name)) {
                            new AlertDialog.Builder(this)
                                    .setTitle("Overwrite saved calculation?")
                                    .setMessage("A profile named “" + name + "” already exists.")
                                    .setNegativeButton("Keep existing", null)
                                    .setPositiveButton("Overwrite", (confirm, choice) -> saveProfile(name))
                                    .show();
                        } else {
                            saveProfile(name);
                        }
                    }
                })
                .show();
    }

    private void saveProfile(String name) {
        try {
            JSONObject profiles = readSavedProfiles();
            profiles.put(name, captureCurrentCalculation());
            preferences.edit().putString(PROFILES_STORAGE_KEY, profiles.toString()).apply();
            Toast.makeText(this, "Saved “" + name + "”.", Toast.LENGTH_SHORT).show();
        } catch (JSONException error) {
            Toast.makeText(this, "Could not save this calculation.", Toast.LENGTH_SHORT).show();
        }
    }

    private void promptLoadProfile() {
        JSONObject profiles = readSavedProfiles();
        ArrayList<String> names = savedProfileNames(profiles);
        if (names.isEmpty()) {
            Toast.makeText(this, "No saved calculations yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] choices = names.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Load calculation")
                .setItems(choices, (dialog, which) -> loadProfile(choices[which]))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void loadProfile(String name) {
        JSONObject snapshot = readSavedProfiles().optJSONObject(name);
        if (snapshot == null) {
            Toast.makeText(this, "This saved calculation could not be read.", Toast.LENGTH_SHORT).show();
            return;
        }

        rendering = true;
        android.content.SharedPreferences.Editor editor = preferences.edit();
        for (Map.Entry<String, EditText> entry : fields.entrySet()) {
            String fieldName = entry.getKey();
            double fallback = value(fieldName, 0.0);
            double restored = snapshot.optDouble(fieldName, fallback);
            if (!Double.isFinite(restored) || restored < 0.0) restored = fallback;
            editor.putLong(key(fieldName), Double.doubleToLongBits(restored));
            entry.getValue().setText(number(restored));
        }

        boolean engineAbove16L = snapshot.optBoolean("carEngineAbove16L",
                storedBoolean("carEngineAbove16L", false));
        boolean employerPaysRunningCosts = snapshot.optBoolean("carOperatingCostsPaidByEmployer",
                storedBoolean("carOperatingCostsPaidByEmployer", false));
        boolean chauffeur = snapshot.optBoolean("carChauffeurProvided",
                storedBoolean("carChauffeurProvided", false));
        boolean whollyOfficial = snapshot.optBoolean("carUsedWhollyOfficial",
                storedBoolean("carUsedWhollyOfficial", false));
        boolean resident = snapshot.optBoolean("residentIndividual",
                storedBoolean("residentIndividual", true));

        editor.putBoolean(key("carEngineAbove16L"), engineAbove16L);
        editor.putBoolean(key("carOperatingCostsPaidByEmployer"), employerPaysRunningCosts);
        editor.putBoolean(key("carChauffeurProvided"), chauffeur);
        editor.putBoolean(key("carUsedWhollyOfficial"), whollyOfficial);
        editor.putBoolean(key("residentIndividual"), resident);
        editor.apply();

        carEngineAbove16L.setChecked(engineAbove16L);
        carOperatingCostsPaidByEmployer.setChecked(employerPaysRunningCosts);
        carChauffeurProvided.setChecked(chauffeur);
        carUsedWhollyOfficial.setChecked(whollyOfficial);
        residentIndividual.setChecked(resident);
        rendering = false;
        calculateAndRender();
        Toast.makeText(this, "Loaded “" + name + "”.", Toast.LENGTH_SHORT).show();
    }

    private void promptDeleteProfile() {
        JSONObject profiles = readSavedProfiles();
        ArrayList<String> names = savedProfileNames(profiles);
        if (names.isEmpty()) {
            Toast.makeText(this, "No saved calculations to delete.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] choices = names.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Delete saved calculation")
                .setItems(choices, (dialog, which) -> {
                    String selected = choices[which];
                    new AlertDialog.Builder(this)
                            .setTitle("Delete “" + selected + "”?")
                            .setMessage("This removes the saved profile. Your current calculator values will not change.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Delete", (confirm, choice) -> {
                                JSONObject updated = readSavedProfiles();
                                updated.remove(selected);
                                preferences.edit().putString(PROFILES_STORAGE_KEY, updated.toString()).apply();
                                Toast.makeText(this, "Deleted “" + selected + "”.", Toast.LENGTH_SHORT).show();
                            })
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private TextView outputValue(LinearLayout parent, String caption) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(5), 0, dp(7));
        TextView title = label(caption, 11, MUTED, false);
        row.addView(title);
        TextView value = label("—", 17, INK, true);
        value.setPadding(0, dp(2), 0, 0);
        row.addView(value);
        parent.addView(row);
        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        parent.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        return value;
    }

    private LinearLayout collapsibleCard(LinearLayout parent, String title, boolean expanded) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(13), dp(10), dp(13), dp(12));
        panel.setBackground(rounded(Color.rgb(247, 249, 246), LINE, 14));
        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
        panelLp.topMargin = dp(9);
        parent.addView(panel, panelLp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(dp(38));
        TextView heading = label(title, 10, ACCENT, true);
        heading.setLetterSpacing(0.045f);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView indicator = label(expanded ? "−" : "+", 20, ACCENT, true);
        indicator.setGravity(Gravity.CENTER);
        indicator.setContentDescription(expanded ? "Collapse section" : "Expand section");
        header.addView(indicator, new LinearLayout.LayoutParams(dp(32), dp(36)));
        header.setClickable(true);
        header.setFocusable(true);

        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setVisibility(expanded ? View.VISIBLE : View.GONE);
        panel.addView(header);
        panel.addView(section);

        header.setOnClickListener(v -> {
            boolean show = section.getVisibility() != View.VISIBLE;
            section.setVisibility(show ? View.VISIBLE : View.GONE);
            indicator.setText(show ? "−" : "+");
            indicator.setContentDescription(show ? "Collapse section" : "Expand section");
        });
        return section;
    }

    private LinearLayout horizontal() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private CheckBox addOption(LinearLayout panel, String name, String caption, boolean defaultValue) {
        CheckBox option = new CheckBox(this);
        option.setText(caption);
        option.setTextSize(12);
        option.setTextColor(INK);
        option.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        option.setChecked(storedBoolean(name, defaultValue));
        LinearLayout.LayoutParams optionLp = new LinearLayout.LayoutParams(-1, -2);
        optionLp.topMargin = dp(3);
        panel.addView(option, optionLp);
        option.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) {
                saveBoolean(name, checked);
                calculateAndRender();
            }
        });
        return option;
    }

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(13), dp(12), dp(13), dp(13));
        panel.setBackground(rounded(Color.rgb(247, 249, 246), LINE, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(11);
        parent.addView(panel, lp);
        TextView heading = label(title, 10, ACCENT, true);
        heading.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams headingLp = new LinearLayout.LayoutParams(-1, -2);
        headingLp.bottomMargin = dp(7);
        panel.addView(heading, headingLp);
        return panel;
    }

    private void addField(LinearLayout panel, String name, String title, double defaultValue, String help) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        TextView caption = label(title, 12, INK, true);
        caption.setLineSpacing(dp(1), 1f);
        details.addView(caption);
        if (!help.isEmpty()) {
            TextView hint = label(help, 10, MUTED, false);
            hint.setPadding(0, dp(3), dp(8), dp(2));
            hint.setLineSpacing(dp(1), 1f);
            details.addView(hint);
        }
        // Label, helper text and entry control each get the full available width.
        // Avoid a fixed-width side-by-side edit field: font/display scaling varies
        // substantially between Android devices.
        row.setOrientation(LinearLayout.VERTICAL);
        row.addView(details, new LinearLayout.LayoutParams(-1, -2));
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextSize(14);
        input.setTextColor(INK);
        input.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        input.setPadding(dp(8), dp(5), dp(8), dp(5));
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setBackground(rounded(Color.WHITE, LINE, 9));
        input.setText(number(stored(name, defaultValue)));
        // Keep zero a one-tap choice for percentage and optional payroll assumptions.
        // Only the current annual base is intentionally direct-entry only.
        LinearLayout controlRow = horizontal();
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        controlRow.addView(input, inputLp);
        if (!"annualBase".equals(name)) {
            Button setZero = new Button(this);
            setZero.setText("Set 0");
            setZero.setAllCaps(false);
            setZero.setTextSize(11);
            setZero.setTextColor(ACCENT);
            setZero.setPadding(dp(7), 0, dp(7), 0);
            setZero.setMinWidth(0);
            setZero.setMinimumWidth(0);
            setZero.setBackground(rounded(PANEL, LINE, 9));
            setZero.setContentDescription("Set " + title + " to zero");
            LinearLayout.LayoutParams zeroLp = new LinearLayout.LayoutParams(dp(76), dp(44));
            zeroLp.leftMargin = dp(7);
            controlRow.addView(setZero, zeroLp);
            setZero.setOnClickListener(v -> {
                input.setText("0");
                input.setSelection(input.length());
            });
        }
        LinearLayout.LayoutParams controlLp = new LinearLayout.LayoutParams(-1, dp(48));
        controlLp.topMargin = dp(5);
        row.addView(controlRow, controlLp);
        fields.put(name, input);
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!rendering) {
                    save(name, parse(s.toString(), defaultValue));
                    calculateAndRender();
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        input.addTextChangedListener(watcher);
        watchers.add(watcher);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = dp(5);
        panel.addView(row, rowLp);
        View line = new View(this);
        line.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(-1, dp(1));
        lineLp.topMargin = dp(6);
        panel.addView(line, lineLp);
    }

    private String number(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.000001) return String.format(Locale.US, "%.0f", value);
        return String.format(Locale.US, "%.2f", value);
    }

    private double parse(String value, double fallback) {
        try {
            String cleaned = value.replace(",", "").replace("₹", "").trim();
            return cleaned.isEmpty() ? 0.0 : Math.max(0.0, Double.parseDouble(cleaned));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private IndiaSalaryCalculator.Inputs readInputs() {
        IndiaSalaryCalculator.Inputs in = new IndiaSalaryCalculator.Inputs();
        in.annualBase = value("annualBase", 4000000.0);
        in.basicSharePct = value("basicSharePct", 50.0);
        in.employerNpsPctOfBasic = value("employerNpsPctOfBasic", 14.0);
        in.employeePfPctOfBasic = value("employeePfPctOfBasic", 12.0);
        in.employerPfPctOfBasic = value("employerPfPctOfBasic", 12.0);
        in.gratuityPctOfBasic = value("gratuityPctOfBasic", 4.81);
        in.carLeaseMonthly = value("carLeaseMonthly", 20000.0);
        in.carEngineAbove16L = carEngineAbove16L != null && carEngineAbove16L.isChecked();
        in.carOperatingCostsPaidByEmployer = carOperatingCostsPaidByEmployer != null
                && carOperatingCostsPaidByEmployer.isChecked();
        in.carChauffeurProvided = carChauffeurProvided != null && carChauffeurProvided.isChecked();
        in.carUsedWhollyOfficial = carUsedWhollyOfficial != null && carUsedWhollyOfficial.isChecked();
        in.eligibleReimbursementAnnual = value("eligibleReimbursementAnnual", 360000.0);
        in.professionalTaxAnnual = value("professionalTaxAnnual", 2500.0);
        in.otherPostTaxDeductionsAnnual = value("otherPostTaxDeductionsAnnual", 0.0);
        in.discretionaryInvestmentMonthly = value("discretionaryInvestmentMonthly", 0.0);
        in.residentIndividual = residentIndividual != null && residentIndividual.isChecked();
        return in;
    }

    private double value(String name, double fallback) {
        EditText edit = fields.get(name);
        return edit == null ? stored(name, fallback) : parse(edit.getText().toString(), fallback);
    }

    private void calculateAndRender() {
        if (fields.isEmpty()) return;
        try {
            IndiaSalaryCalculator.Inputs currentInputs = readInputs();
            double increasePct = value("baseIncreasePct", 0.0);
            IndiaSalaryCalculator.Result currentResult = IndiaSalaryCalculator.calculate(currentInputs);
            IndiaSalaryCalculator.Inputs projectedInputs =
                    IndiaSalaryCalculator.withBaseIncrease(currentInputs, increasePct);
            IndiaSalaryCalculator.Result projectedResult =
                    IndiaSalaryCalculator.calculate(projectedInputs);

            monthlyTakeHome.setText(fmt(projectedResult.monthlyTakeHome));
            monthlyComparison.setText("Current " + compactMoney(currentResult.monthlyTakeHome)
                    + "  ·  Increase " + signedCompactMoney(
                    projectedResult.monthlyTakeHome - currentResult.monthlyTakeHome) + " / month");
            projectedBase.setText(fmt(projectedInputs.annualBase));
            increaseAmount.setText(fmt(projectedInputs.annualBase - currentInputs.annualBase));
            annualTax.setText(fmt(projectedResult.annualTax));
            fixedCtc.setText(fmt(projectedResult.fixedCtc));

            if (carPerquisiteSummary != null) {
                carPerquisiteSummary.setText("Calculated taxable perquisite: "
                        + fmt(projectedResult.carPerquisiteMonthly) + " / month · "
                        + fmt(projectedResult.carPerquisiteAnnual) + " / year.");
            }
            if (resultRows != null) renderBreakdown(projectedInputs, projectedResult);
        } catch (IllegalArgumentException error) {
            monthlyComparison.setText(error.getMessage());
            Toast.makeText(this, error.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private String compactMoney(double amount) {
        double value = Math.abs(amount);
        if (value >= 10000000.0) {
            return "₹" + String.format(Locale.US, "%.2fCr", value / 10000000.0);
        }
        if (value >= 100000.0) {
            return "₹" + String.format(Locale.US, "%.2fL", value / 100000.0);
        }
        if (value >= 1000.0) {
            return "₹" + String.format(Locale.US, "%.1fK", value / 1000.0);
        }
        return fmt(value);
    }

    private String signedCompactMoney(double amount) {
        return (amount >= 0.0 ? "+" : "−") + compactMoney(Math.abs(amount));
    }

    private void renderBreakdown(IndiaSalaryCalculator.Inputs in, IndiaSalaryCalculator.Result r) {
        if (resultRows == null) return;
        // Reuse the exact same value formatting as the sticky headline.
        String monthlyDisplay = fmt(r.monthlyTakeHome);
        resultRows.removeAllViews();
        breakdownGroup("Salary allocation");
        row("Annual fixed base", r.annualBase);
        row("Basic (" + number(in.basicSharePct) + "% of base)", r.basic);
        row("Employer NPS allocated within base", -r.employerNps);
        row("Cash salary after employer NPS", r.annualBase - r.employerNps);
        row("Employee PF deducted from cash", -r.employeePf);
        row("Tax-exempt reimbursement included in base", -r.eligibleReimbursement);

        breakdownGroup("Taxable income and tax");
        row("Standard deduction", -r.standardDeduction);
        row("Lease EMI taxable-salary adjustment", -r.carLeaseAnnual);
        row("Car-use perquisite added to taxable income · tax only", r.carPerquisiteAnnual);
        row("Taxable income", r.taxableIncome);
        row("Income tax after rebate / marginal relief", r.taxBeforeSurcharge);
        row("Surcharge", r.surcharge);
        row("Health & education cess", r.cess);

        breakdownGroup("What reduces bank credit");
        row("Professional tax", -r.professionalTax);
        row("Car lease salary recovery", -r.carLeaseAnnual);
        row("Other post-tax payroll deductions", -r.otherPostTaxDeductions);
        row("Discretionary investment / MIP contribution", -r.discretionaryInvestmentAnnual);
        row("Annual bank take-home", r.annualTakeHome);
        rowFormatted("Monthly bank take-home (annual ÷ 12)", monthlyDisplay);

        breakdownGroup("Employer additions to CTC");
        row("Employer PF added to CTC", r.employerPf);
        row("Gratuity provision added to CTC", r.gratuity);
        row("Fixed CTC · excludes bonus / ESOPs", r.fixedCtc);
    }

    private void breakdownGroup(String title) {
        TextView heading = label(title.toUpperCase(Locale.US), 9, ACCENT, true);
        heading.setLetterSpacing(0.06f);
        heading.setPadding(0, dp(12), 0, dp(3));
        resultRows.addView(heading);
    }

    private void row(String name, double amount) {
        rowFormatted(name, fmt(amount));
    }

    private void rowFormatted(String name, String formattedAmount) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.VERTICAL);
        line.setPadding(0, dp(7), 0, dp(7));
        TextView left = label(name, 12, MUTED, false);
        left.setLineSpacing(dp(1), 1f);
        line.addView(left, new LinearLayout.LayoutParams(-1, -2));
        TextView right = label(formattedAmount, 14, INK, true);
        right.setGravity(Gravity.START);
        right.setPadding(0, dp(3), 0, 0);
        line.addView(right, new LinearLayout.LayoutParams(-1, -2));
        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        resultRows.addView(line);
        resultRows.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private String fmt(double value) {
        return money.format(Math.round(value));
    }

    @Override protected void onDestroy() {
        for (TextWatcher watcher : watchers) {
            // Views own their watchers; no asynchronous callbacks are retained by the activity.
        }
        super.onDestroy();
    }
}