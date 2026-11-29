package cl.ipvg.nutrivi;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.google.android.material.progressindicator.LinearProgressIndicator;

public class PasosFragment extends Fragment {

    private TextView tvPasosHoy, tvPasosSemanal, tvPasosMensual;
    private LinearProgressIndicator progressPasosDetalle;
    private StepReceiver stepReceiver;
    private int pasosActuales = 0;
    private int metaPasos = 10000;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_pasos, container, false);

        tvPasosHoy = view.findViewById(R.id.tv_pasos_hoy);
        tvPasosSemanal = view.findViewById(R.id.tv_pasos_semanal);
        tvPasosMensual = view.findViewById(R.id.tv_pasos_mensual);
        progressPasosDetalle = view.findViewById(R.id.progress_pasos_detalle);

        stepReceiver = new StepReceiver();
        cargarDatos();
        actualizarUI();

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        cargarDatos();
        actualizarUI();
        try {
            IntentFilter filter = new IntentFilter(StepCounterService.ACTION_STEP_UPDATE);
            ContextCompat.registerReceiver(requireContext(), stepReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (Exception e) {
            Log.e("PasosFragment", "Error registrando receiver de pasos", e);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        try {
            if (stepReceiver != null && getContext() != null) {
                requireContext().unregisterReceiver(stepReceiver);
            }
        } catch (Exception e) {
            Log.e("PasosFragment", "Error desregistrando receiver de pasos", e);
        }
    }

    private void cargarDatos() {
        if (!isAdded() || getContext() == null) return;
        pasosActuales = NutriViPrefs.getStepsToday(requireContext());
        metaPasos = NutriViPrefs.getStepsGoal(requireContext());
        if (progressPasosDetalle != null) {
            progressPasosDetalle.setMax(metaPasos);
        }
    }

    private void actualizarUI() {
        if (!isAdded()) return;
        if (tvPasosHoy != null) tvPasosHoy.setText(String.valueOf(pasosActuales));
        if (progressPasosDetalle != null) progressPasosDetalle.setProgress(pasosActuales, true);

        if (getContext() != null) {
            int semanal = NutriViPrefs.getWeeklyStepsAverage(requireContext(), pasosActuales);
            int mensual = NutriViPrefs.getMonthlyStepsAverage(requireContext(), pasosActuales);

            if (tvPasosSemanal != null) tvPasosSemanal.setText(semanal + " pasos diarios (Basado en tus registros)");
            if (tvPasosMensual != null) tvPasosMensual.setText(mensual + " pasos diarios (Basado en tus registros)");
        }
    }

    private class StepReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (StepCounterService.ACTION_STEP_UPDATE.equals(intent.getAction())) {
                pasosActuales = intent.getIntExtra(StepCounterService.EXTRA_STEPS, 0);
                actualizarUI();
            }
        }
    }
}
