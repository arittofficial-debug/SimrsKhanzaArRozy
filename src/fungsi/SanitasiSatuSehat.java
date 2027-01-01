package fungsi;

import java.util.regex.Pattern;
import javax.swing.text.JTextComponent;

/**
 * Pembersih isian sebelum data pemeriksaan disimpan, supaya Observation
 * SATUSEHAT tidak ditolak.
 *
 * - Teks SOAP: karakter kontrol ilegal (U+0000-U+0008, U+000B-U+000C,
 *   U+000E-U+001F) dihapus, spasi di awal/akhir di-trim. TAB, ENTER (LF/CR)
 *   dan simbol medis seperti ± ° < > ≤ ≥ tetap dipertahankan. Isi klinis
 *   tidak diubah.
 * - Angka TTV: koma otomatis diganti titik (36,5 menjadi 36.5).
 * - GCS: ditulis 3 angka tanpa pemisah (456). Koma, titik, tanda hubung,
 *   garis miring dan spasi dibuang, karena service SATUSEHAT mengirim
 *   nilai GCS langsung sebagai angka.
 */
public final class SanitasiSatuSehat {

    private static final Pattern KONTROL_ILEGAL = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]");

    private SanitasiSatuSehat() {
    }

    /** Hapus karakter kontrol ilegal lalu trim. TAB/LF/CR dan simbol medis tetap. */
    public static String bersih(String teks) {
        if (teks == null) {
            return "";
        }
        String hasil = KONTROL_ILEGAL.matcher(teks).replaceAll("").trim();
        if (!hasil.equals(teks.trim())) {
            System.out.println("SanitasiSatuSehat : karakter kontrol ilegal dihapus dari isian");
        }
        return hasil;
    }

    /** Bersihkan isi kolom teks (SOAP, alergi, dll). Kolom hanya diubah kalau isinya berubah. */
    public static void bersihkan(JTextComponent... kolom) {
        for (JTextComponent k : kolom) {
            if (k != null) {
                String asli = k.getText();
                String hasil = bersih(asli);
                if (!hasil.equals(asli)) {
                    k.setText(hasil);
                }
            }
        }
    }

    /** Ganti koma menjadi titik di kolom angka TTV. */
    public static void komaJadiTitik(JTextComponent... kolom) {
        for (JTextComponent k : kolom) {
            if (k != null && k.getText().indexOf(',') >= 0) {
                k.setText(k.getText().replace(',', '.'));
            }
        }
    }

    /** GCS: buang pemisah (, . - / spasi) dan huruf E/V/M, contoh 4,5,6 / 4-5-6 / E4V5M6 menjadi 456. */
    public static void gcsTanpaPemisah(JTextComponent... kolom) {
        for (JTextComponent k : kolom) {
            if (k != null) {
                String hasil = k.getText().replaceAll("[,.\\-/\\s\u2013\u2014EeVvMm]", "");
                if (!hasil.equals(k.getText())) {
                    k.setText(hasil);
                }
            }
        }
    }

    /** Pasang GCS: pemisah tidak bisa diketik, dan dibersihkan lagi saat kursor keluar (untuk isian hasil paste). */
    public static void pasangGCS(JTextComponent... kolom) {
        for (JTextComponent k : kolom) {
            if (k == null) {
                continue;
            }
            k.addKeyListener(new java.awt.event.KeyAdapter() {
                @Override
                public void keyTyped(java.awt.event.KeyEvent e) {
                    char c = e.getKeyChar();
                    if (c == ',' || c == '.' || c == '-' || c == '/' || c == ' ') {
                        e.consume();
                    }
                }
            });
            k.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override
                public void focusLost(java.awt.event.FocusEvent e) {
                    gcsTanpaPemisah(k);
                }
            });
        }
    }

    /**
     * Pasang otomatis:
     * - kolom angka TTV: koma langsung jadi titik saat diketik, dan dicek lagi saat kursor keluar (untuk isian hasil paste);
     * - kolom teks SOAP: dibersihkan saat kursor keluar dari kolom.
     */
    public static void pasang(JTextComponent[] kolomTeks, JTextComponent[] kolomAngka) {
        if (kolomAngka != null) {
            for (JTextComponent k : kolomAngka) {
                if (k == null) {
                    continue;
                }
                k.addKeyListener(new java.awt.event.KeyAdapter() {
                    @Override
                    public void keyTyped(java.awt.event.KeyEvent e) {
                        if (e.getKeyChar() == ',') {
                            e.setKeyChar('.');
                        }
                    }
                });
                k.addFocusListener(new java.awt.event.FocusAdapter() {
                    @Override
                    public void focusLost(java.awt.event.FocusEvent e) {
                        komaJadiTitik(k);
                    }
                });
            }
        }
        if (kolomTeks != null) {
            for (JTextComponent k : kolomTeks) {
                if (k == null) {
                    continue;
                }
                k.addFocusListener(new java.awt.event.FocusAdapter() {
                    @Override
                    public void focusLost(java.awt.event.FocusEvent e) {
                        bersihkan(k);
                    }
                });
            }
        }
    }
}
