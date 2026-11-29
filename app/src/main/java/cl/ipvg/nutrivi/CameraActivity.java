package cl.ipvg.nutrivi;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CameraActivity extends AppCompatActivity {

    private static final String TAG = "CameraActivity";
    private static final int MAX_IMAGE_DIMENSION = 1024;
    private static final int HTTP_TIMEOUT_MS = 15000;
    private static final String PROMPT_ANALISIS =
            "Analiza esta imagen. Si contiene cualquier tipo de comida, bebida o alimento, " +
            "identifica el nombre del plato o bebida y estima las calorías totales. " +
            "Si no es comida ni bebida, indica 'Alimento o bebida no detectado'. " +
            "Responde estrictamente en este formato exacto: " +
            "Plato: [Nombre del plato o bebida] | Calorías: [Número] kcal.";

    private File currentPhotoFile;
    private Uri currentPhotoUri;

    private final ActivityResultLauncher<String> requestCameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    lanzarCamara();
                } else {
                    Toast.makeText(this, "Se requiere permiso de cámara para escanear alimentos", Toast.LENGTH_LONG).show();
                    finish();
                }
            });

    private final ActivityResultLauncher<Uri> takePictureLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (success && currentPhotoFile != null && currentPhotoFile.exists()) {
                    Bitmap bitmap = cargarYEscalarBitmap(currentPhotoFile);
                    limpiarArchivoTemporal();
                    if (bitmap != null) {
                        Toast.makeText(this, "Analizando comida con IA...", Toast.LENGTH_LONG).show();
                        analizarComidaConIA(bitmap);
                    } else {
                        Toast.makeText(this, "No se pudo procesar la foto capturada", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                } else {
                    limpiarArchivoTemporal();
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_camera);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        iniciarFlujoCamara();
    }

    private void iniciarFlujoCamara() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            lanzarCamara();
        } else {
            requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void lanzarCamara() {
        try {
            File cacheDir = new File(getCacheDir(), "camera");
            if (!cacheDir.exists() && !cacheDir.mkdirs()) {
                Toast.makeText(this, "No se pudo preparar almacenamiento temporal", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            limpiarArchivoTemporal();
            currentPhotoFile = File.createTempFile("comida_", ".jpg", cacheDir);
            currentPhotoUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    currentPhotoFile
            );
            takePictureLauncher.launch(currentPhotoUri);
        } catch (Exception e) {
            Log.e(TAG, "No se pudo iniciar la cámara", e);
            Toast.makeText(this, "No se encontró aplicación de cámara", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private Bitmap cargarYEscalarBitmap(File file) {
        Bitmap original = BitmapFactory.decodeFile(file.getAbsolutePath());
        if (original == null) return null;

        int width = original.getWidth();
        int height = original.getHeight();
        int maxDim = Math.max(width, height);
        if (maxDim <= MAX_IMAGE_DIMENSION) {
            return original;
        }

        float scale = (float) MAX_IMAGE_DIMENSION / maxDim;
        int newWidth = Math.round(width * scale);
        int newHeight = Math.round(height * scale);
        Bitmap scaled = Bitmap.createScaledBitmap(original, newWidth, newHeight, true);
        if (scaled != original) {
            original.recycle();
        }
        return scaled;
    }

    private void limpiarArchivoTemporal() {
        if (currentPhotoFile != null && currentPhotoFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            currentPhotoFile.delete();
        }
        currentPhotoFile = null;
        currentPhotoUri = null;
    }

    private void analizarComidaConIA(Bitmap bitmap) {
        new Thread(() -> {
            try {
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, byteArrayOutputStream);
                byte[] byteArray = byteArrayOutputStream.toByteArray();
                String base64Image = Base64.encodeToString(byteArray, Base64.NO_WRAP);

                String rawOpenAiKey = BuildConfig.OPENAI_API_KEY;
                String rawGeminiKey = BuildConfig.GEMINI_API_KEY;

                String openAiKey = rawOpenAiKey != null ? rawOpenAiKey.replace("\"", "").replace("'", "").trim() : "";
                String geminiKey = rawGeminiKey != null ? rawGeminiKey.replace("\"", "").replace("'", "").trim() : "";

                boolean tieneOpenAi = !openAiKey.isEmpty();
                boolean tieneGemini = !geminiKey.isEmpty();

                if (!tieneOpenAi && !tieneGemini) {
                    mostrarErrorYFinalizar("Configura OPENAI_API_KEY o GEMINI_API_KEY en local.properties");
                    return;
                }

                // 1) Intenta con OpenAI; si falla, 2) respaldo con Gemini
                if (tieneOpenAi) {
                    boolean ok = analizarConOpenAi(base64Image, openAiKey);
                    if (ok) return;
                    Log.w(TAG, "OpenAI falló, probando con Gemini");
                }

                if (tieneGemini) {
                    analizarConGemini(base64Image, geminiKey);
                } else {
                    mostrarErrorYFinalizar("Error en OpenAI. Revisa tu saldo o API Key (no hay clave de Gemini de respaldo).");
                }
            } catch (Exception e) {
                Log.e(TAG, "Excepción procesando imagen", e);
                mostrarErrorYFinalizar("Error: " + e.getMessage());
            }
        }).start();
    }

    private boolean analizarConOpenAi(String base64Image, String apiKey) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://api.openai.com/v1/chat/completions");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(HTTP_TIMEOUT_MS);
            conn.setReadTimeout(HTTP_TIMEOUT_MS);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
            conn.setDoOutput(true);

            JSONObject jsonBody = new JSONObject();
            jsonBody.put("model", "gpt-4o-mini");
            jsonBody.put("max_tokens", 300);

            JSONArray messages = new JSONArray();
            JSONObject userMessage = new JSONObject();
            userMessage.put("role", "user");

            JSONArray contentArray = new JSONArray();

            JSONObject textObj = new JSONObject();
            textObj.put("type", "text");
            textObj.put("text", PROMPT_ANALISIS);
            contentArray.put(textObj);

            JSONObject imageObj = new JSONObject();
            imageObj.put("type", "image_url");
            JSONObject urlObj = new JSONObject();
            urlObj.put("url", "data:image/jpeg;base64," + base64Image);
            imageObj.put("image_url", urlObj);
            contentArray.put(imageObj);

            userMessage.put("content", contentArray);
            messages.put(userMessage);
            jsonBody.put("messages", messages);

            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = jsonBody.toString().getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            int responseCode = conn.getResponseCode();
            if (responseCode == HttpURLConnection.HTTP_OK) {
                String response = leerStream(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                JSONObject jsonResponse = new JSONObject(response);
                String resultText = jsonResponse.getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content");

                runOnUiThread(() -> mostrarResultadoIA(resultText));
                return true;
            } else {
                if (conn.getErrorStream() != null) {
                    String err = leerStream(new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8));
                    Log.e("ChatGPTError", "Error OpenAI [" + responseCode + "]: " + err);
                }
                return false;
            }
        } catch (Exception e) {
            Log.e("ChatGPTError", "Excepción OpenAI", e);
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private List<String> obtenerModelosGemini(String apiKey) {
        List<String> estables = new ArrayList<>();
        List<String> experimentales = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200&key=" + apiKey.trim());
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(HTTP_TIMEOUT_MS);
            conn.setReadTimeout(HTTP_TIMEOUT_MS);
            conn.setRequestMethod("GET");
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                Log.e("GeminiError", "No se pudo listar modelos, código: " + code);
                return estables;
            }
            String body = leerStream(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));

            JSONArray arr = new JSONObject(body).getJSONArray("models");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.getJSONObject(i);
                String name = m.getString("name");
                String lower = name.toLowerCase(Locale.ROOT);
                JSONArray methods = m.optJSONArray("supportedGenerationMethods");
                boolean soportaGenerar = false;
                if (methods != null) {
                    for (int j = 0; j < methods.length(); j++) {
                        if ("generateContent".equals(methods.getString(j))) {
                            soportaGenerar = true;
                        }
                    }
                }
                boolean esTexto = lower.contains("flash")
                        && !lower.contains("image") && !lower.contains("tts")
                        && !lower.contains("live") && !lower.contains("audio");
                if (soportaGenerar && esTexto) {
                    if (lower.contains("preview") || lower.contains("exp")) {
                        experimentales.add(name);
                    } else {
                        estables.add(name);
                    }
                }
            }
        } catch (Exception e) {
            Log.e("GeminiError", "Excepción listando modelos", e);
        } finally {
            if (conn != null) conn.disconnect();
        }
        estables.addAll(experimentales);
        return estables;
    }

    private void analizarConGemini(String base64Image, String apiKey) {
        List<String> modelos = obtenerModelosGemini(apiKey);
        if (modelos.isEmpty()) {
            modelos.add("models/gemini-1.5-flash");
            modelos.add("models/gemini-1.5-flash-latest");
        }
        int maxIntentos = Math.min(modelos.size(), 4);
        String[] endpoints = new String[maxIntentos];
        for (int i = 0; i < maxIntentos; i++) {
            endpoints[i] = "https://generativelanguage.googleapis.com/v1beta/" + modelos.get(i) + ":generateContent?key=";
            Log.d("GeminiModelo", "Candidato " + (i + 1) + ": " + modelos.get(i));
        }

        try {
            JSONObject jsonBody = new JSONObject();
            JSONArray contentsArray = new JSONArray();
            JSONObject contentObj = new JSONObject();
            JSONArray partsArray = new JSONArray();

            JSONObject textPart = new JSONObject();
            textPart.put("text", PROMPT_ANALISIS);
            partsArray.put(textPart);

            JSONObject imagePart = new JSONObject();
            JSONObject inlineData = new JSONObject();
            inlineData.put("mime_type", "image/jpeg");
            inlineData.put("data", base64Image);
            imagePart.put("inline_data", inlineData);
            partsArray.put(imagePart);

            contentObj.put("parts", partsArray);
            contentsArray.put(contentObj);
            jsonBody.put("contents", contentsArray);

            boolean exito = false;
            int ultimoCodigo = 404;

            for (String baseEndpoint : endpoints) {
                HttpURLConnection conn = null;
                try {
                    String urlString = baseEndpoint + apiKey.trim();
                    URL url = new URL(urlString);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(HTTP_TIMEOUT_MS);
                    conn.setReadTimeout(HTTP_TIMEOUT_MS);
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setDoOutput(true);

                    try (OutputStream os = conn.getOutputStream()) {
                        byte[] input = jsonBody.toString().getBytes(StandardCharsets.UTF_8);
                        os.write(input, 0, input.length);
                    }

                    int responseCode = conn.getResponseCode();
                    ultimoCodigo = responseCode;

                    if (responseCode == HttpURLConnection.HTTP_OK) {
                        String response = leerStream(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                        JSONObject jsonResponse = new JSONObject(response);
                        String resultText = jsonResponse.getJSONArray("candidates")
                                .getJSONObject(0)
                                .getJSONObject("content")
                                .getJSONArray("parts")
                                .getJSONObject(0)
                                .getString("text");

                        exito = true;
                        runOnUiThread(() -> mostrarResultadoIA(resultText));
                        break;
                    }
                } catch (Exception e) {
                    Log.e("GeminiError", "Error intentando endpoint: " + baseEndpoint, e);
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }

            if (!exito) {
                mostrarErrorYFinalizar("Error en Gemini (Código: " + ultimoCodigo + ")");
            }
        } catch (Exception e) {
            Log.e("GeminiError", "Excepción Gemini", e);
            mostrarErrorYFinalizar("Error: " + e.getMessage());
        }
    }

    private String leerStream(InputStreamReader reader) throws Exception {
        try (BufferedReader in = new BufferedReader(reader)) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        }
    }

    private void mostrarErrorYFinalizar(String mensaje) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    private int extraerCalorias(String resultado) {
        if (resultado == null) return -1;
        String lower = resultado.toLowerCase(Locale.ROOT);
        if (lower.contains("no detectado")) {
            return -1;
        }

        Matcher primary = Pattern.compile("Calor[ií]as\\s*:\\s*(\\d+)", Pattern.CASE_INSENSITIVE).matcher(resultado);
        if (primary.find()) {
            return parsePositiveInt(primary.group(1));
        }

        Matcher fallback = Pattern.compile("(\\d+)\\s*kcal", Pattern.CASE_INSENSITIVE).matcher(resultado);
        if (fallback.find()) {
            return parsePositiveInt(fallback.group(1));
        }

        return -1;
    }

    private int parsePositiveInt(String value) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void mostrarResultadoIA(String resultado) {
        if (isFinishing() || isDestroyed()) return;

        int calorias = extraerCalorias(resultado);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Resultado del Análisis IA")
                .setMessage(resultado)
                .setCancelable(false);

        if (calorias > 0) {
            builder.setPositiveButton("Registrar (" + calorias + " kcal)", (dialog, which) -> {
                int totalHoy = NutriViPrefs.addCalories(this, calorias);
                Toast.makeText(this, "¡" + calorias + " kcal registradas! Total hoy: " + totalHoy + " kcal", Toast.LENGTH_SHORT).show();
                finish();
            });
            builder.setNegativeButton("Repetir foto", (dialog, which) -> iniciarFlujoCamara());
            builder.setNeutralButton("Cancelar", (dialog, which) -> finish());
        } else {
            builder.setPositiveButton("Repetir foto", (dialog, which) -> iniciarFlujoCamara());
            builder.setNegativeButton("Cerrar", (dialog, which) -> finish());
        }

        builder.show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        limpiarArchivoTemporal();
    }
}
