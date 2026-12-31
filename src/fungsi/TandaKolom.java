package fungsi;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableModel;

/**
 * Renderer kolom yang menempelkan tanda (badge) di sebelah isi sel, misalnya:
 * - No.Rawat + "Rujukan Internal" kalau ada di tabel rujukan_internal_poli;
 * - No.RM + "Data Pasien Tidak Lengkap" kalau status nikah pasien masih JOMBLO.
 * Warna baris tetap mengikuti renderer tabel yang sudah ada; isi sel tidak diubah.
 * Data dibaca sekaligus untuk semua baris di tabel (satu query), lalu disimpan paling lama 30 detik.
 */
public class TandaKolom extends JPanel implements TableCellRenderer {
    private static final long SIMPAN_MS = 30000;

    private final int kolomNoRawat;
    private final String sqlCari;
    private final String keterangan;
    private final JLabel lblNoRawat = new JLabel();
    private final JLabel lblTanda = new JLabel();
    private final Set<String> rujukan = new HashSet<>();
    private final Set<String> sudahDicek = new HashSet<>();
    private long terakhir = 0;

    /** Tanda "Rujukan Internal" di kolom No.Rawat. */
    public static TandaKolom rujukanInternal(int kolomNoRawat) {
        return new TandaKolom(kolomNoRawat, "Rujukan Internal", new Color(0, 120, 140), Color.WHITE,
                "select distinct no_rawat from rujukan_internal_poli where no_rawat in (", "Pasien rujukan internal poli");
    }

    /** Tanda peringatan "Data Pasien Tidak Lengkap" di kolom No.RM (status nikah masih JOMBLO). */
    public static TandaKolom dataPasienTidakLengkap(int kolomNoRM) {
        return new TandaKolom(kolomNoRM, "Data Pasien Tidak Lengkap", new Color(255, 193, 7), new Color(60, 40, 0),
                "select no_rkm_medis from pasien where stts_nikah='JOMBLO' and no_rkm_medis in (",
                "Status nikah pasien masih JOMBLO: lengkapi data pasien di Data Pasien");
    }

    /**
     * @param kolomNoRawat kolom model yang isinya dicari (dan diberi tanda)
     * @param teks teks tanda
     * @param sqlCari query yang diakhiri "in (", mengembalikan nilai kolom yang perlu diberi tanda
     */
    public TandaKolom(int kolomNoRawat, String teks, Color latar, Color tulisan, String sqlCari, String keterangan) {
        super();
        this.sqlCari = sqlCari;
        this.keterangan = keterangan;
        setLayout(new javax.swing.BoxLayout(this, javax.swing.BoxLayout.X_AXIS));
        this.kolomNoRawat = kolomNoRawat;
        setOpaque(true);
        lblNoRawat.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 0));
        lblTanda.setOpaque(true);
        lblTanda.setText(" " + teks + " ");
        lblTanda.setBackground(latar);
        lblTanda.setForeground(tulisan);
        lblTanda.setFont(new Font("Tahoma", Font.BOLD, 9));
        add(lblNoRawat);
        add(javax.swing.Box.createHorizontalStrut(4));
        add(lblTanda); // ukuran pas dengan teks, tidak melebar
        add(javax.swing.Box.createHorizontalGlue());
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
        Component dasar = table.getDefaultRenderer(Object.class)
                .getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
        setBackground(dasar.getBackground());
        lblNoRawat.setForeground(dasar.getForeground());
        lblNoRawat.setFont(dasar.getFont());
        if (dasar instanceof javax.swing.JComponent) {
            setBorder(((javax.swing.JComponent) dasar).getBorder());
        }
        String noRawat = value == null ? "" : value.toString().trim();
        lblNoRawat.setText(noRawat);
        boolean tanda = false;
        try {
            tanda = !noRawat.isEmpty() && rujukan(table.getModel(), noRawat);
        } catch (Exception e) {
            tanda = false;
        }
        lblTanda.setVisible(tanda);
        setToolTipText(tanda ? keterangan : null);
        return this;
    }

    private boolean rujukan(TableModel model, String noRawat) {
        long sekarang = System.currentTimeMillis();
        if (sekarang - terakhir > SIMPAN_MS || !sudahDicek.contains(noRawat)) {
            muat(model);
            terakhir = sekarang;
        }
        return rujukan.contains(noRawat);
    }

    private void muat(TableModel model) {
        List<String> semua = new ArrayList<>();
        for (int i = 0; i < model.getRowCount(); i++) {
            Object o = model.getValueAt(i, kolomNoRawat);
            String n = o == null ? "" : o.toString().trim();
            if (!n.isEmpty()) {
                semua.add(n);
            }
        }
        Set<String> hasil = new HashSet<>();
        try {
            for (int awal = 0; awal < semua.size(); awal += 500) {
                List<String> bagian = semua.subList(awal, Math.min(semua.size(), awal + 500));
                StringBuilder tanda = new StringBuilder();
                for (int i = 0; i < bagian.size(); i++) {
                    tanda.append(i == 0 ? "?" : ",?");
                }
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sqlCari + tanda + ")")) {
                    for (int i = 0; i < bagian.size(); i++) {
                        ps.setString(i + 1, bagian.get(i));
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            hasil.add(rs.getString(1));
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Tanda kolom : " + e);
            return;
        }
        rujukan.clear();
        rujukan.addAll(hasil);
        sudahDicek.clear();
        sudahDicek.addAll(semua);
    }
}
