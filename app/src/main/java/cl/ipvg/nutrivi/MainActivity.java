package cl.ipvg.nutrivi;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_PERMISSIONS = 1001;
    private BottomNavigationView bottomNavigationView;
    private FloatingActionButton fabAddCalories;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        ReminderScheduler.scheduleAll(this);
        solicitarPermisosNecesarios();

        bottomNavigationView = findViewById(R.id.bottom_navigation);
        fabAddCalories = findViewById(R.id.fab_add_calories);

        bottomNavigationView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                cargarFragment(new DashboardFragment());
                return true;
            } else if (itemId == R.id.nav_community) {
                cargarFragment(new CommunityFragment());
                return true;
            } else if (itemId == R.id.nav_pasos) {
                cargarFragment(new PasosFragment());
                return true;
            } else if (itemId == R.id.nav_agua) {
                cargarFragment(new AguaFragment());
                return true;
            }
            return false;
        });

        fabAddCalories.setOnClickListener(view -> mostrarOpcionesDeRegistro());

        if (savedInstanceState == null) {
            bottomNavigationView.setSelectedItemId(R.id.nav_home);
        }

        verificarAdministrador();
    }

    private void solicitarPermisosNecesarios() {
        List<String> permisosFaltantes = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permisosFaltantes.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            permisosFaltantes.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (!permisosFaltantes.isEmpty()) {
            ActivityCompat.requestPermissions(
                    this,
                    permisosFaltantes.toArray(new String[0]),
                    REQUEST_PERMISSIONS
            );
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS) {
            for (int i = 0; i < permissions.length; i++) {
                boolean granted = i < grantResults.length && grantResults[i] == PackageManager.PERMISSION_GRANTED;
                if (Manifest.permission.POST_NOTIFICATIONS.equals(permissions[i]) && !granted) {
                    Toast.makeText(this, "Activa las notificaciones para recibir tus recordatorios.", Toast.LENGTH_LONG).show();
                } else if (Manifest.permission.ACTIVITY_RECOGNITION.equals(permissions[i])) {
                    if (granted) {
                        try {
                            Intent serviceIntent = new Intent(this, StepCounterService.class);
                            ContextCompat.startForegroundService(this, serviceIntent);
                        } catch (Exception ignored) {}
                    } else {
                        Toast.makeText(this, "Activa el permiso de actividad física para contar tus pasos.", Toast.LENGTH_LONG).show();
                    }
                }
            }
        }
    }

    private void mostrarOpcionesDeRegistro() {
        Intent intent = new Intent(MainActivity.this, CameraActivity.class);
        startActivity(intent);
    }

    private void cargarFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }

    private void verificarAdministrador() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (AdminActivity.esAdministrador(user)) {
            new AlertDialog.Builder(this)
                    .setTitle("Panel de Administrador")
                    .setMessage("Has iniciado sesión como Administrador. ¿Deseas abrir el panel de reportes?")
                    .setPositiveButton("Abrir Panel", (dialog, which) -> {
                        Intent intent = new Intent(MainActivity.this, AdminActivity.class);
                        startActivity(intent);
                    })
                    .setNegativeButton("Cerrar", null)
                    .show();
        }
    }
}
