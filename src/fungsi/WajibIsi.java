package fungsi;

import java.awt.Color;
import java.awt.Container;
import java.awt.Font;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.text.JTextComponent;

/**
 * Kolom wajib isi: tanda * merah di sebelah kanan kolom, dan pengecekan sebelum Simpan/Ganti.
 */
public final class WajibIsi {
    private static final Color MERAH = new Color(220, 0, 0);

    private WajibIsi() {
    }

    /** Beri tanda * merah di sebelah kanan setiap kolom (hanya untuk panel tanpa layout). */
    public static void tandai(JComponent... kolom) {
        for (JComponent k : kolom) {
            if (k == null) {
                continue;
            }
            Container p = k.getParent();
            if (p == null || p.getLayout() != null) {
                continue;
            }
            JLabel bintang = new JLabel("*");
            bintang.setName("LblWajib");
            bintang.setForeground(MERAH);
            bintang.setFont(k.getFont().deriveFont(Font.BOLD, 13f));
            bintang.setToolTipText("Wajib diisi");
            p.add(bintang);
            p.setComponentZOrder(bintang, 0);
            bintang.setBounds(k.getX() + k.getWidth() + 1, k.getY() - 3, 8, k.getHeight());
        }
    }

    /**
     * Cek kolom wajib. Isi berpasangan: nama kolom, komponen isian, nama kolom, komponen isian, ...
     * @return true jika semua sudah terisi; false jika ada yang kosong (pesan ditampilkan, kursor ke kolom kosong pertama)
     */
    public static boolean cek(Object... pasangan) {
        StringBuilder kosong = new StringBuilder();
        JComponent pertama = null;
        for (int i = 0; i + 1 < pasangan.length; i += 2) {
            Object k = pasangan[i + 1];
            if (k instanceof JTextComponent && ((JTextComponent) k).getText().trim().isEmpty()) {
                kosong.append("\n- ").append(pasangan[i]);
                if (pertama == null) {
                    pertama = (JComponent) k;
                }
            }
        }
        if (pertama == null) {
            return true;
        }
        JOptionPane.showMessageDialog(null,
                "Kolom wajib berikut belum diisi :" + kosong,
                "Wajib Diisi", JOptionPane.WARNING_MESSAGE);
        pertama.requestFocus();
        return false;
    }

    /** Isian yang hanya berisi tanda - (strip/minus) dianggap kosong, karena tidak terhitung di SATUSEHAT. */
    public static void kosongkanStrip(JTextComponent... kolom) {
        for (JTextComponent k : kolom) {
            if (k != null && k.getText().trim().matches("[-\u2013\u2014]+")) {
                k.setText("");
            }
        }
    }

    /** Pasang pengosongan strip otomatis saat kursor keluar dari kolom. */
    public static void pasangKosongkanStrip(JTextComponent... kolom) {
        for (JTextComponent k : kolom) {
            if (k != null) {
                k.addFocusListener(new java.awt.event.FocusAdapter() {
                    @Override
                    public void focusLost(java.awt.event.FocusEvent e) {
                        kosongkanStrip(k);
                    }
                });
            }
        }
    }

    /** Catatan "Note : * Wajib diisi" (panel tanpa layout). Tetap jelas walau form di-disable. */
    public static void pasangCatatan(java.awt.Container panel, int x, int y, int lebar, int tinggi) {
        javax.swing.JLabel catatan = new javax.swing.JLabel("<html>Note : <font color='#ff0000'><b>*</b></font> Wajib diisi</html>") {
            @Override
            public void setEnabled(boolean b) {
                super.setEnabled(true);
            }
        };
        catatan.setName("LblCatatanWajib");
        catatan.setFont(new java.awt.Font("Tahoma", 2, 11));
        panel.add(catatan);
        catatan.setBounds(x, y, lebar, tinggi);
    }
}
