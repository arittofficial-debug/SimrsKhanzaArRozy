package fungsi;

import java.awt.Component;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/**
 * NIK sementara untuk pasien yang tidak membawa KTP/KK.
 * Format 16 angka: "00" + tanggal jam pembuatan (yyyyMMddHHmmss). Tidak ada kode provinsi 00,
 * jadi tidak mungkin sama dengan NIK asli; waktu pembuatan bisa dibaca dari NIK itu sendiri.
 */
public final class NikSementara {
    private static final DateTimeFormatter POLA = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter TAMPIL = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

    private NikSementara() {
    }

    public static boolean cek(String nik) {
        return nik != null && nik.trim().matches("00\\d{14}") && waktu(nik) != null;
    }

    /** Waktu pembuatan NIK sementara, atau null kalau bukan NIK sementara. */
    public static LocalDateTime waktu(String nik) {
        try {
            String n = nik.trim();
            return n.matches("00\\d{14}") ? LocalDateTime.parse(n.substring(2), POLA) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Buat NIK sementara baru yang belum dipakai pasien lain. */
    public static String buat() {
        LocalDateTime t = LocalDateTime.now().withNano(0);
        for (int i = 0; i < 120; i++) {
            String nik = "00" + t.plusSeconds(i).format(POLA);
            if (!sudahDipakai(nik)) {
                return nik;
            }
        }
        return "00" + t.plusSeconds(120).format(POLA);
    }

    private static boolean sudahDipakai(String nik) {
        try {
            Connection c = koneksiDB.condb();
            try (PreparedStatement ps = c.prepareStatement("select count(*) from pasien where no_ktp=?")) {
                ps.setString(1, nik);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() && rs.getInt(1) > 0;
                }
            }
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Popup daftar pasien yang masih memakai NIK sementara lebih dari 1 jam.
     * Dipanggil setiap kali form Registrasi / IGD dibuka. Tidak muncul apa-apa kalau tidak ada.
     */
    public static void tampilkanPengingat(Component induk) {
        List<Object[]> data = new ArrayList<>();
        LocalDateTime batas = LocalDateTime.now().minusHours(1);
        try {
            Connection c = koneksiDB.condb();
            try (PreparedStatement ps = c.prepareStatement(
                    "select no_rkm_medis,nm_pasien,no_ktp from pasien where no_ktp like '00%' and length(no_ktp)=16 order by no_ktp");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDateTime w = waktu(rs.getString(3));
                    if (w != null && !w.isAfter(batas)) {
                        data.add(new Object[]{rs.getString(1), rs.getString(2), rs.getString(3), w.format(TAMPIL)});
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Notif NIK sementara : " + e);
            return;
        }
        if (data.isEmpty()) {
            return;
        }
        DefaultTableModel model = new DefaultTableModel(new Object[]{"No.RM", "Nama Pasien", "NIK Sementara", "Sejak"}, 0) {
            @Override
            public boolean isCellEditable(int r, int k) {
                return false;
            }
        };
        for (Object[] baris : data) {
            model.addRow(baris);
        }
        JTable tabel = new JTable(model);
        tabel.getColumnModel().getColumn(0).setPreferredWidth(70);
        tabel.getColumnModel().getColumn(1).setPreferredWidth(220);
        tabel.getColumnModel().getColumn(2).setPreferredWidth(130);
        tabel.getColumnModel().getColumn(3).setPreferredWidth(110);
        JScrollPane gulung = new JScrollPane(tabel);
        gulung.setPreferredSize(new java.awt.Dimension(560, Math.min(260, 40 + data.size() * 18)));
        Object[] isi = {
            data.size() + " pasien masih memakai NIK sementara (tanpa KTP) lebih dari 1 jam.\n"
            + "Minta KTP/KK pasien, lalu edit NIK di Data Pasien.",
            gulung
        };
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(induk, isi,
                "Pengingat NIK Sementara", JOptionPane.WARNING_MESSAGE));
    }
}
