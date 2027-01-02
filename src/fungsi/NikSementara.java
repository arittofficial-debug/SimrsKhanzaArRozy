package fungsi;

import java.awt.Component;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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

    /** Awalan nomor paspor WNA di kolom no_ktp, supaya tidak tertukar dengan NIK yang salah ketik. */
    public static final String AWALAN_WNA = "WNA-";

    private NikSementara() {
    }

    /** true kalau isian memakai awalan paspor WNA (nomornya belum tentu valid). */
    public static boolean wna(String nik) {
        return nik != null && nik.trim().toUpperCase().startsWith(AWALAN_WNA);
    }

    /** Paspor valid: 6-9 huruf/angka tanpa spasi atau simbol, minimal ada satu angka. */
    public static boolean pasporValid(String nik) {
        return nik != null && nik.trim().matches(AWALAN_WNA + "(?=[A-Z]*\\d)[A-Z0-9]{6,9}");
    }

    /** Paspor dirapikan: huruf besar, tanpa spasi. Selain paspor WNA dikembalikan apa adanya. */
    public static String rapikan(String nik) {
        return wna(nik) ? nik.replaceAll("\\s+", "").toUpperCase() : nik;
    }

    /**
     * Pasien tidak berkenan menunjukkan KTP: NIK sementara dengan awalan 01 (bukan 00).
     * Tidak muncul di popup pengingat. Hanya Rekam Medis yang boleh mengubah status ini.
     */
    public static boolean menolak(String nik) {
        return nik != null && nik.trim().startsWith("01") && cek("00" + nik.trim().substring(2));
    }

    /** NIK pasien yang tersimpan di database ("" kalau kosong), atau null kalau pasien tidak ada / gagal dibaca. */
    public static String tersimpan(String norm) {
        try {
            Connection c = koneksiDB.condb();
            try (PreparedStatement ps = c.prepareStatement("select ifnull(no_ktp,'') from pasien where no_rkm_medis=?")) {
                ps.setString(1, norm);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString(1).trim() : null;
                }
            }
        } catch (Exception e) {
            System.out.println("Notif baca NIK : " + e);
            return null;
        }
    }

    /**
     * Alasan NIK/paspor tidak boleh disimpan, atau null kalau boleh.
     * lama = NIK yang tersimpan sekarang (null untuk pasien baru).
     */
    public static String larangan(String lama, String baru, boolean rekamMedis) {
        if (wna(baru) && !pasporValid(baru)) {
            return "Nomor paspor WNA harus 6-9 huruf/angka, tanpa spasi atau simbol.\nContoh : " + AWALAN_WNA + "A1234567";
        }
        if (rekamMedis) {
            return null;
        }
        if (menolak(baru) && !baru.trim().equals(lama)) {
            return "Status \"tidak berkenan menunjukkan KTP\" hanya bisa diberikan oleh Rekam Medis.";
        }
        if (menolak(lama) && !menolak(baru) && masalah(baru) != null) {
            return "Pasien ini berstatus \"tidak berkenan menunjukkan KTP\".\n"
                    + "Isi NIK asli atau paspor pasien, atau hubungi Rekam Medis untuk mengubah statusnya.";
        }
        return null;
    }

    /** Ubah NIK sementara biasa (00) menjadi tidak berkenan (01) atau sebaliknya; waktu pembuatannya tetap. */
    public static String ubahStatus(String nik, boolean menolak) {
        String dasar = cek(nik) || menolak(nik) ? nik.trim() : buat();
        return (menolak ? "01" : "00") + dasar.substring(2);
    }

    /** Daftar pasien yang tidak berkenan menunjukkan KTP, untuk dipantau Rekam Medis. */
    public static void tampilkanDaftarMenolak(Component induk) {
        DefaultTableModel model = new DefaultTableModel(new Object[]{"No.RM", "Nama Pasien", "NIK Sementara", "Dibuat", "Registrasi Terakhir"}, 0) {
            @Override
            public boolean isCellEditable(int r, int k) {
                return false;
            }
        };
        try {
            Connection c = koneksiDB.condb();
            try (PreparedStatement ps = c.prepareStatement(
                    "select pasien.no_rkm_medis,pasien.nm_pasien,pasien.no_ktp,"
                    + "(select date_format(max(reg_periksa.tgl_registrasi),'%d-%m-%Y') from reg_periksa where reg_periksa.no_rkm_medis=pasien.no_rkm_medis) "
                    + "from pasien where pasien.no_ktp like '01%' and length(pasien.no_ktp)=16 order by pasien.no_ktp desc");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String nik = rs.getString(3).trim();
                    if (menolak(nik)) {
                        model.addRow(new Object[]{rs.getString(1), rs.getString(2), nik,
                            waktu("00" + nik.substring(2)).format(TAMPIL), rs.getString(4) == null ? "-" : rs.getString(4)});
                    }
                }
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(induk, "Gagal membaca daftar pasien : " + e.getMessage());
            return;
        }
        if (model.getRowCount() == 0) {
            JOptionPane.showMessageDialog(induk, "Tidak ada pasien yang berstatus tidak berkenan menunjukkan KTP.");
            return;
        }
        JTable tabel = new JTable(model);
        int[] lebar = {70, 220, 130, 120, 120};
        for (int i = 0; i < lebar.length; i++) {
            tabel.getColumnModel().getColumn(i).setPreferredWidth(lebar[i]);
        }
        JScrollPane gulung = new JScrollPane(tabel);
        gulung.setPreferredSize(new java.awt.Dimension(700, Math.min(400, 40 + model.getRowCount() * 18)));
        JOptionPane.showMessageDialog(induk, new Object[]{model.getRowCount() + " pasien tidak berkenan menunjukkan KTP.", gulung},
                "Pasien Tidak Berkenan Menunjukkan KTP", JOptionPane.INFORMATION_MESSAGE);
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
     * Keterangan masalah NIK, atau null kalau NIK terlihat valid (16 angka, kode provinsi wajar).
     * Hanya cek format lokal, tidak menghubungi SATUSEHAT.
     */
    public static String masalah(String nik) {
        String n = nik == null ? "" : nik.trim();
        if (n.isEmpty() || n.matches("-+")) {
            return "NIK kosong";
        }
        if (wna(n)) {
            return pasporValid(n) ? null : "Nomor paspor WNA tidak valid";
        }
        if (menolak(n)) {
            return null; // tidak berkenan menunjukkan KTP, sudah ditandai Rekam Medis
        }
        if (cek(n)) {
            return "NIK sementara (tanpa KTP) sejak " + waktu(n).format(TAMPIL) + ", " + lama(waktu(n));
        }
        if (!n.matches("\\d{16}")) {
            return "NIK bukan 16 angka";
        }
        if (Integer.parseInt(n.substring(0, 2)) < 11 || n.matches("(\\d)\\1{15}")) {
            return "NIK tidak valid";
        }
        return null;
    }

    private static String lama(LocalDateTime sejak) {
        long menit = Math.max(0, java.time.Duration.between(sejak, LocalDateTime.now()).toMinutes());
        if (menit < 60) {
            return menit + " menit lalu";
        }
        return (menit / 60) + " jam " + (menit % 60) + " menit lalu";
    }

    /**
     * Catatan NB satu baris di sebelah kanan isian form Registrasi / IGD.
     */
    public static void pasangCatatanNB(java.awt.Container form, int x, int y, int lebar, int tinggi) {
        javax.swing.JLabel label = new javax.swing.JLabel("NB : Jika ada pasien NIK-nya belum valid, akan muncul warning") {
            @Override
            public void setEnabled(boolean b) {
                super.setEnabled(true); // tetap jelas walau form di-disable
            }
        };
        label.setName("LblCatatanNIK");
        label.setForeground(new java.awt.Color(255, 0, 0));
        label.setFont(new java.awt.Font("Tahoma", 3, 10));
        form.add(label);
        label.setBounds(x, y, lebar, tinggi);
    }

    /**
     * Popup daftar pasien yang NIK-nya belum valid, dipisah per kategori:
     * igd=true  : pasien IGD (poli IGDK), untuk form IGD;
     * igd=false : pasien registrasi rawat jalan selain IGD, untuk form Registrasi.
     * Isinya pasien dengan NIK sementara (kategori dari registrasi terakhirnya; belum pernah registrasi = Registrasi),
     * ditambah pasien yang registrasi hari ini dengan NIK kosong / bukan 16 angka / tidak valid.
     * Dipanggil setiap kali form Registrasi / IGD dibuka. Tidak muncul apa-apa kalau tidak ada.
     */
    public static void tampilkanPengingat(Component induk, boolean igd) {
        java.util.Map<String, Object[]> data = new java.util.LinkedHashMap<>();
        try {
            Connection c = koneksiDB.condb();
            try (PreparedStatement ps = c.prepareStatement(
                    "select pasien.no_rkm_medis,pasien.nm_pasien,pasien.no_ktp,"
                    + "(select reg_periksa.kd_poli from reg_periksa where reg_periksa.no_rkm_medis=pasien.no_rkm_medis "
                    + "order by reg_periksa.tgl_registrasi desc,reg_periksa.jam_reg desc limit 1) "
                    + "from pasien where pasien.no_ktp like '00%' and length(pasien.no_ktp)=16 order by pasien.no_ktp");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (cek(rs.getString(3)) && "IGDK".equals(rs.getString(4)) == igd) {
                        data.put(rs.getString(1), new Object[]{rs.getString(1), rs.getString(2), rs.getString(3), masalah(rs.getString(3))});
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "select distinct pasien.no_rkm_medis,pasien.nm_pasien,ifnull(pasien.no_ktp,'') from reg_periksa "
                    + "inner join pasien on pasien.no_rkm_medis=reg_periksa.no_rkm_medis where reg_periksa.tgl_registrasi=curdate() "
                    + "and reg_periksa.kd_poli" + (igd ? "=" : "<>") + "'IGDK'");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String m = masalah(rs.getString(3));
                    if (m != null && !data.containsKey(rs.getString(1))) {
                        data.put(rs.getString(1), new Object[]{rs.getString(1), rs.getString(2), rs.getString(3), m});
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Notif NIK belum valid : " + e);
            return;
        }
        if (data.isEmpty()) {
            return;
        }
        DefaultTableModel model = new DefaultTableModel(new Object[]{"No.RM", "Nama Pasien", "NIK", "Keterangan"}, 0) {
            @Override
            public boolean isCellEditable(int r, int k) {
                return false;
            }
        };
        for (Object[] baris : data.values()) {
            model.addRow(baris);
        }
        JTable tabel = new JTable(model);
        tabel.getColumnModel().getColumn(0).setPreferredWidth(70);
        tabel.getColumnModel().getColumn(1).setPreferredWidth(200);
        tabel.getColumnModel().getColumn(2).setPreferredWidth(130);
        tabel.getColumnModel().getColumn(3).setPreferredWidth(320);
        JScrollPane gulung = new JScrollPane(tabel);
        gulung.setPreferredSize(new java.awt.Dimension(720, Math.min(300, 40 + data.size() * 18)));
        Object[] isi = {
            data.size() + " pasien " + (igd ? "IGD" : "Registrasi Rawat Jalan") + " NIK-nya belum valid (NIK sementara / tanpa KTP / tidak sesuai).\n"
            + "Minta KTP/KK pasien, lalu edit NIK di Data Pasien supaya data Encounter SATUSEHAT bisa terkirim.\n"
            + "WNA : klik tombol WNA lalu isi nomor paspor. Tidak berkenan menunjukkan KTP : hubungi Rekam Medis.",
            gulung
        };
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(induk, isi,
                "Pengingat NIK Belum Valid - " + (igd ? "IGD" : "Registrasi"), JOptionPane.WARNING_MESSAGE));
    }
}
