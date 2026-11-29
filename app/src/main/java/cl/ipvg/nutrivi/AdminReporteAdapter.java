package cl.ipvg.nutrivi;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class AdminReporteAdapter extends RecyclerView.Adapter<AdminReporteAdapter.ReporteViewHolder> {

    public interface OnReporteClickListener {
        void onReporteClick(Reporte reporte, int position);
    }

    private final List<Reporte> reporteList;
    private final OnReporteClickListener clickListener;

    public AdminReporteAdapter(List<Reporte> reporteList, OnReporteClickListener clickListener) {
        this.reporteList = reporteList;
        this.clickListener = clickListener;
    }

    @NonNull
    @Override
    public ReporteViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_reporte, parent, false);
        return new ReporteViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReporteViewHolder holder, int position) {
        Reporte reporte = reporteList.get(position);
        holder.tvReceta.setText("Plato: " + reporte.getReceta());
        holder.tvMotivo.setText("Motivo: " + reporte.getMotivo());
        holder.tvAutor.setText("Creado por: " + reporte.getAutorReceta());
        holder.tvPor.setText("Reportado por: " + reporte.getReportadoPor());

        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) {
                int adapterPos = holder.getBindingAdapterPosition();
                if (adapterPos != RecyclerView.NO_POSITION) {
                    clickListener.onReporteClick(reporteList.get(adapterPos), adapterPos);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return reporteList != null ? reporteList.size() : 0;
    }

    public static class ReporteViewHolder extends RecyclerView.ViewHolder {
        TextView tvReceta, tvMotivo, tvAutor, tvPor;

        public ReporteViewHolder(@NonNull View itemView) {
            super(itemView);
            tvReceta = itemView.findViewById(R.id.tvReporteReceta);
            tvMotivo = itemView.findViewById(R.id.tvReporteMotivo);
            tvAutor = itemView.findViewById(R.id.tvReporteAutor);
            tvPor = itemView.findViewById(R.id.tvReportePor);
        }
    }
}
