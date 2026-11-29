package cl.ipvg.nutrivi;

import android.os.Bundle;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class AdminActivity extends AppCompatActivity {

    private static final String[] ADMIN_EMAILS = {
            "fernando.villanuevasoto9@gmail.com",
            "admin@nutrivi.cl"
    };

    private RecyclerView recyclerView;
    private AdminReporteAdapter adapter;
    private List<Reporte> reporteList;
    private FirebaseFirestore db;

    public static boolean esAdministrador(FirebaseUser user) {
        if (user == null || user.getEmail() == null) {
            return false;
        }
        String email = user.getEmail().trim();
        for (String adminEmail : ADMIN_EMAILS) {
            if (adminEmail.equalsIgnoreCase(email)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!esAdministrador(FirebaseAuth.getInstance().getCurrentUser())) {
            Toast.makeText(this, "Acceso denegado: solo administradores", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_admin);

        recyclerView = findViewById(R.id.recyclerViewReportes);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        reporteList = new ArrayList<>();
        adapter = new AdminReporteAdapter(reporteList, this::mostrarOpcionesReporte);
        recyclerView.setAdapter(adapter);

        db = FirebaseFirestore.getInstance();
        cargarReportes();
    }

    private void cargarReportes() {
        db.collection("reportes_recetas")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    reporteList.clear();
                    for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                        Reporte reporte = doc.toObject(Reporte.class);
                        reporte.setId(doc.getId());
                        reporteList.add(reporte);
                    }
                    Collections.sort(reporteList, (a, b) -> Long.compare(b.getFecha(), a.getFecha()));
                    adapter.notifyDataSetChanged();
                    if (reporteList.isEmpty()) {
                        Toast.makeText(this, "No hay reportes pendientes", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Error al cargar reportes: " + e.getMessage(), Toast.LENGTH_SHORT).show()
                );
    }

    private void mostrarOpcionesReporte(Reporte reporte, int position) {
        new AlertDialog.Builder(this)
                .setTitle("Gestionar Reporte")
                .setMessage("Plato: " + reporte.getReceta() + "\nMotivo: " + reporte.getMotivo())
                .setPositiveButton("Marcar como resuelto", (dialog, which) -> eliminarReporte(reporte, position))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void eliminarReporte(Reporte reporte, int position) {
        if (reporte.getId() == null) {
            Toast.makeText(this, "ID de reporte inválido", Toast.LENGTH_SHORT).show();
            return;
        }
        db.collection("reportes_recetas").document(reporte.getId())
                .delete()
                .addOnSuccessListener(aVoid -> {
                    if (position >= 0 && position < reporteList.size()) {
                        reporteList.remove(position);
                        adapter.notifyItemRemoved(position);
                    } else {
                        cargarReportes();
                    }
                    Toast.makeText(this, "Reporte resuelto y eliminado", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Error al eliminar reporte: " + e.getMessage(), Toast.LENGTH_SHORT).show()
                );
    }
}
