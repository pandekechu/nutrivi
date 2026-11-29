package cl.ipvg.nutrivi;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Iterator;
import java.util.Locale;

public final class NutriViPrefs {
    private static final String TAG = "NutriViPrefs";
    private static final String PREF_NAME = "nutrivi_user_data";
    private static final String KEY_WATER_TODAY = "water_today";
    private static final String KEY_WATER_DATE = "water_date";
    private static final String KEY_WATER_HISTORY = "water_history";
    private static final String KEY_WATER_GOAL = "water_goal";
    private static final String KEY_CALORIE_GOAL = "calorie_goal";
    private static final String KEY_STEPS_GOAL = "steps_goal";
    private static final String KEY_STEPS_TODAY = "steps_today";
    private static final String KEY_STEPS_DATE = "steps_date";
    private static final String KEY_STEPS_HISTORY = "steps_history";
    private static final String KEY_CALORIES_TODAY = "calories_today";
    private static final String KEY_CALORIES_DATE = "calories_date";

    private static final int MAX_HISTORY_DAYS = 30;

    private NutriViPrefs() {}

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    private static String hoy() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    // Vasos de agua consumidos hoy; si cambió el día, parte de cero
    public static int getWaterToday(Context context) {
        SharedPreferences prefs = getPrefs(context);
        if (!hoy().equals(prefs.getString(KEY_WATER_DATE, ""))) {
            return 0;
        }
        return prefs.getInt(KEY_WATER_TODAY, 0);
    }

    public static void setWaterToday(Context context, int vasos) {
        String today = hoy();
        SharedPreferences prefs = getPrefs(context);
        JSONObject history = updateHistory(prefs.getString(KEY_WATER_HISTORY, "{}"), today, vasos);
        prefs.edit()
                .putString(KEY_WATER_DATE, today)
                .putInt(KEY_WATER_TODAY, vasos)
                .putString(KEY_WATER_HISTORY, history.toString())
                .apply();
    }

    // Pasos realizados hoy; si cambió el día, parte de cero
    public static int getStepsToday(Context context) {
        SharedPreferences prefs = getPrefs(context);
        if (!hoy().equals(prefs.getString(KEY_STEPS_DATE, ""))) {
            return 0;
        }
        return prefs.getInt(KEY_STEPS_TODAY, 0);
    }

    public static void setStepsToday(Context context, int steps) {
        String today = hoy();
        int safeSteps = Math.max(0, steps);
        SharedPreferences prefs = getPrefs(context);
        JSONObject history = updateHistory(prefs.getString(KEY_STEPS_HISTORY, "{}"), today, safeSteps);
        prefs.edit()
                .putString(KEY_STEPS_DATE, today)
                .putInt(KEY_STEPS_TODAY, safeSteps)
                .putString(KEY_STEPS_HISTORY, history.toString())
                .apply();
    }

    public static int getWaterGoal(Context context) {
        return getPrefs(context).getInt(KEY_WATER_GOAL, 8);
    }

    public static void setWaterGoal(Context context, int goal) {
        getPrefs(context).edit().putInt(KEY_WATER_GOAL, goal).apply();
    }

    public static int getCalorieGoal(Context context) {
        return getPrefs(context).getInt(KEY_CALORIE_GOAL, 2000);
    }

    public static void setCalorieGoal(Context context, int goal) {
        getPrefs(context).edit().putInt(KEY_CALORIE_GOAL, goal).apply();
    }

    // Calorías consumidas hoy; si cambió el día, parte de cero
    public static int getCaloriesToday(Context context) {
        SharedPreferences prefs = getPrefs(context);
        if (!hoy().equals(prefs.getString(KEY_CALORIES_DATE, ""))) {
            return 0;
        }
        return prefs.getInt(KEY_CALORIES_TODAY, 0);
    }

    // Suma calorías al total de hoy y devuelve el nuevo total
    public static int addCalories(Context context, int kcal) {
        int total = getCaloriesToday(context) + kcal;
        getPrefs(context).edit()
                .putString(KEY_CALORIES_DATE, hoy())
                .putInt(KEY_CALORIES_TODAY, total)
                .apply();
        return total;
    }

    public static int getStepsGoal(Context context) {
        return getPrefs(context).getInt(KEY_STEPS_GOAL, 10000);
    }

    // Promedio real semanal (últimos 7 días registrados) de agua
    public static float getWeeklyWaterAverage(Context context, int currentWater) {
        return calculateAverage(getPrefs(context).getString(KEY_WATER_HISTORY, "{}"), currentWater, 7);
    }

    // Promedio real mensual (últimos 30 días registrados) de agua
    public static float getMonthlyWaterAverage(Context context, int currentWater) {
        return calculateAverage(getPrefs(context).getString(KEY_WATER_HISTORY, "{}"), currentWater, 30);
    }

    // Promedio real semanal (últimos 7 días registrados) de pasos
    public static int getWeeklyStepsAverage(Context context, int currentSteps) {
        return Math.round(calculateAverage(getPrefs(context).getString(KEY_STEPS_HISTORY, "{}"), currentSteps, 7));
    }

    // Promedio real mensual (últimos 30 días registrados) de pasos
    public static int getMonthlyStepsAverage(Context context, int currentSteps) {
        return Math.round(calculateAverage(getPrefs(context).getString(KEY_STEPS_HISTORY, "{}"), currentSteps, 30));
    }

    private static JSONObject updateHistory(String rawJson, String today, int value) {
        JSONObject history = parseJson(rawJson);
        try {
            history.put(today, value);
            pruneOldEntries(history, MAX_HISTORY_DAYS);
        } catch (Exception e) {
            Log.e(TAG, "Error actualizando historial", e);
        }
        return history;
    }

    private static float calculateAverage(String rawJson, int currentTodayValue, int daysWindow) {
        JSONObject history = parseJson(rawJson);
        String today = hoy();
        if (currentTodayValue > 0 || history.has(today)) {
            try {
                history.put(today, Math.max(0, currentTodayValue));
            } catch (Exception ignored) {}
        }

        String cutoffDate = dateDaysAgo(daysWindow - 1);
        long sum = 0;
        int count = 0;

        Iterator<String> keys = history.keys();
        while (keys.hasNext()) {
            String dateKey = keys.next();
            if (dateKey.compareTo(cutoffDate) >= 0 && dateKey.compareTo(today) <= 0) {
                sum += Math.max(0, history.optInt(dateKey, 0));
                count++;
            }
        }

        if (count == 0) {
            return 0f;
        }
        float avg = (float) sum / count;
        return Math.round(avg * 10f) / 10f;
    }

    private static void pruneOldEntries(JSONObject history, int keepDays) {
        String cutoffDate = dateDaysAgo(keepDays - 1);
        Iterator<String> keys = history.keys();
        while (keys.hasNext()) {
            String dateKey = keys.next();
            if (!isValidDate(dateKey) || dateKey.compareTo(cutoffDate) < 0) {
                keys.remove();
            }
        }
    }

    private static JSONObject parseJson(String rawJson) {
        try {
            return new JSONObject(rawJson != null ? rawJson : "{}");
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static String dateDaysAgo(int days) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -days);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    private static boolean isValidDate(String dateStr) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setLenient(false);
        try {
            sdf.parse(dateStr);
            return true;
        } catch (ParseException e) {
            return false;
        }
    }
}
