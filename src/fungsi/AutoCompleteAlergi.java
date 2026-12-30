package fungsi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.Dimension;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Autocomplete isian alergi berdasarkan referensi ./cache/alergisatusehat.iyem.
 * Contoh: ketik "ud" lalu muncul pilihan "udang (Makanan)". Pilih dengan panah atas/bawah
 * lalu Enter, atau klik. Beberapa alergi dipisah koma, misalnya "udang, amoksisilin".
 */
public final class AutoCompleteAlergi {
    private static final String FILE_REFERENSI = "./cache/alergisatusehat.iyem";
    private static final int MAKS_SARAN = 12;
    private static Map<String, String> referensi;
    private static long terakhirDibaca = -1;

    private final JTextField field;
    private final JPopupMenu popup = new JPopupMenu();
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JList<String> daftar = new JList<>(model);
    private final List<String> kataSaran = new ArrayList<>();
    private boolean sedangMengisi = false;

    private AutoCompleteAlergi(JTextField field) {
        this.field = field;
        daftar.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        daftar.setFocusable(false);
        daftar.setFont(field.getFont());
        daftar.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int i = daftar.locationToIndex(e.getPoint());
                if (i >= 0) {
                    pilih(i);
                }
            }
        });
        JScrollPane scroll = new JScrollPane(daftar);
        scroll.setBorder(null);
        popup.setFocusable(false);
        popup.add(scroll);

        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { jadwalkanSaran(); }
            @Override public void removeUpdate(DocumentEvent e) { jadwalkanSaran(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        field.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                popup.setVisible(false);
            }
        });

        // listener kita harus jalan paling awal, agar Enter/Tab untuk memilih saran
        // tidak dulu dipakai listener bawaan form (pindah ke kolom berikutnya)
        KeyListener[] lama = field.getKeyListeners();
        for (KeyListener k : lama) {
            field.removeKeyListener(k);
        }
        field.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (!popup.isVisible() || model.isEmpty()) {
                    return;
                }
                int i = daftar.getSelectedIndex();
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_DOWN:
                        daftar.setSelectedIndex(Math.min(i + 1, model.size() - 1));
                        daftar.ensureIndexIsVisible(daftar.getSelectedIndex());
                        e.consume();
                        break;
                    case KeyEvent.VK_UP:
                        daftar.setSelectedIndex(Math.max(i - 1, 0));
                        daftar.ensureIndexIsVisible(daftar.getSelectedIndex());
                        e.consume();
                        break;
                    case KeyEvent.VK_ENTER:
                        pilih(i < 0 ? 0 : i);
                        e.consume();
                        break;
                    case KeyEvent.VK_ESCAPE:
                        popup.setVisible(false);
                        e.consume();
                        break;
                    default:
                        break;
                }
            }
        });
        for (KeyListener k : lama) {
            field.addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {
                    if (!e.isConsumed()) {
                        k.keyPressed(e);
                    }
                }
                @Override
                public void keyReleased(KeyEvent e) {
                    k.keyReleased(e);
                }
                @Override
                public void keyTyped(KeyEvent e) {
                    if (!e.isConsumed()) {
                        k.keyTyped(e);
                    }
                }
            });
        }
    }

    /** Pasang autocomplete alergi pada sebuah kolom isian. */
    public static void pasang(JTextField field) {
        if (field != null) {
            field.setToolTipText("Ketik min. 2 huruf, setelah muncul referensi tekan Enter");
            new AutoCompleteAlergi(field);
        }
    }

    /** Pasang autocomplete dan tampilkan catatan NB di sebelah kanan kolom (panel tanpa layout). */
    public static void pasangDenganCatatan(JTextField field, int lebarCatatan) {
        if (field == null) {
            return;
        }
        pasangDenganCatatan(field, field.getX() + field.getWidth() + 12, Math.max(0, field.getY() - 4),
                lebarCatatan, field.getHeight() + 8, false);
    }

    /**
     * Pasang autocomplete dan tampilkan catatan NB di posisi tertentu (panel tanpa layout).
     * sebutAlergi=true menulis "NB Alergi :" (dipakai kalau catatan tidak bersebelahan dengan kolom alergi).
     */
    public static void pasangDenganCatatan(JTextField field, int x, int y, int lebar, int tinggi, boolean sebutAlergi) {
        pasang(field);
        if (field == null || field.getParent() == null || field.getParent().getLayout() != null) {
            return;
        }
        String jarak = sebutAlergi ? "" : "&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;";
        javax.swing.JLabel nb = new javax.swing.JLabel("<html>" + (sebutAlergi ? "NB Alergi :<br>" : "NB : ")
                + "- Setelah muncul referensi, tekan Enter"
                + "<br>" + jarak + "- Jika tidak memiliki alergi, kosongi saja tanpa diisi apapun</html>") {
            @Override
            public void setEnabled(boolean b) {
                super.setEnabled(true); // tetap jelas walau form di-disable
            }
        };
        nb.setName("LblNBAlergi");
        nb.setFont(field.getFont().deriveFont(java.awt.Font.ITALIC, 10f));
        nb.setForeground(new java.awt.Color(110, 110, 110));
        nb.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        nb.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        field.getParent().add(nb);
        nb.setBounds(x, y, lebar, tinggi);
    }

    private static synchronized Map<String, String> muatReferensi() {
        File f = new File(FILE_REFERENSI);
        if (!f.exists()) {
            referensi = new LinkedHashMap<>();
            return referensi;
        }
        if (referensi != null && f.lastModified() == terakhirDibaca) {
            return referensi;
        }
        Map<String, String> hasil = new LinkedHashMap<>();
        try {
            JsonNode alergi = new ObjectMapper().readTree(f).path("alergi");
            if (alergi.isArray()) {
                for (JsonNode n : alergi) {
                    String kata = n.path("keyword").asText().trim();
                    if (!kata.isEmpty() && !hasil.containsKey(kata.toLowerCase(Locale.ROOT))) {
                        hasil.put(kata.toLowerCase(Locale.ROOT), kata + "\t" + kategori(n.path("category").asText()));
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Alergi : " + e);
        }
        referensi = hasil;
        terakhirDibaca = f.lastModified();
        return referensi;
    }

    private static String kategori(String c) {
        switch (c) {
            case "food": return "Makanan";
            case "medication": return "Obat";
            case "environment": return "Lingkungan";
            case "biologic": return "Biologis";
            default: return "Lainnya";
        }
    }

    /** Kata yang sedang diketik: bagian setelah koma terakhir. */
    private int awalKata() {
        String t = field.getText();
        int pos = Math.min(field.getCaretPosition(), t.length());
        int koma = t.lastIndexOf(',', pos - 1);
        int awal = koma + 1;
        while (awal < pos && t.charAt(awal) == ' ') {
            awal++;
        }
        return awal;
    }

    private void jadwalkanSaran() {
        if (!sedangMengisi) {
            SwingUtilities.invokeLater(this::tampilSaran);
        }
    }

    private void tampilSaran() {
        if (!field.isShowing() || !field.isEditable() || !field.hasFocus()) {
            popup.setVisible(false);
            return;
        }
        String t = field.getText();
        int pos = Math.min(field.getCaretPosition(), t.length());
        String ketik = t.substring(awalKata(), pos).trim().toLowerCase(Locale.ROOT);
        model.clear();
        kataSaran.clear();
        if (ketik.length() >= 2) {
            List<String[]> depan = new ArrayList<>();
            List<String[]> tengah = new ArrayList<>();
            for (Map.Entry<String, String> e : muatReferensi().entrySet()) {
                String[] isi = e.getValue().split("\t");
                if (e.getKey().equals(ketik)) {
                    continue;
                }
                if (e.getKey().startsWith(ketik)) {
                    depan.add(isi);
                } else if (e.getKey().contains(ketik)) {
                    tengah.add(isi);
                }
            }
            depan.addAll(tengah);
            for (String[] isi : depan) {
                if (kataSaran.size() >= MAKS_SARAN) {
                    break;
                }
                kataSaran.add(isi[0]);
                model.addElement(isi[0] + "   (" + isi[1] + ")");
            }
        }
        if (model.isEmpty()) {
            popup.setVisible(false);
            return;
        }
        daftar.setVisibleRowCount(Math.min(model.size(), 8));
        daftar.setSelectedIndex(0);
        int lebar = Math.max(field.getWidth(), 220);
        popup.setPopupSize(new Dimension(lebar, daftar.getPreferredScrollableViewportSize().height + 6));
        popup.show(field, 0, field.getHeight());
        field.requestFocusInWindow();
    }

    private void pilih(int i) {
        if (i < 0 || i >= kataSaran.size()) {
            return;
        }
        String t = field.getText();
        int awal = awalKata();
        int pos = Math.min(field.getCaretPosition(), t.length());
        int akhir = t.indexOf(',', pos);
        if (akhir < 0) {
            akhir = t.length();
        }
        String baru = t.substring(0, awal) + kataSaran.get(i) + t.substring(akhir);
        sedangMengisi = true;
        try {
            field.setText(baru);
            field.setCaretPosition(Math.min(awal + kataSaran.get(i).length(), field.getText().length()));
        } finally {
            sedangMengisi = false;
        }
        popup.setVisible(false);
    }
}
