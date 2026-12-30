package bridging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fungsi.koneksiDB;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;

/**
 * Cek apakah NIK pasien sudah terdaftar (punya nomor IHS) di SATUSEHAT.
 * Berbeda dengan SatuSehatCekNIK.tampilIDPasien(), di sini "belum terdaftar" dibedakan dari "gagal dicek".
 * Tidak mencetak NIK, nama, maupun token ke konsol.
 */
public final class SatuSehatCekIHS {
    public static final String TERDAFTAR = "registered";
    public static final String BELUM_TERDAFTAR = "not_found";
    public static final String NIK_TIDAK_VALID = "invalid_nik";
    public static final String GAGAL = "error";

    private static final String SISTEM_NIK = "https://fhir.kemkes.go.id/id/nik";
    private static final String SISTEM_IHS = "https://fhir.kemkes.go.id/id/ihs-number";
    private static final long SIMPAN_TERDAFTAR = 24L * 60 * 60 * 1000;
    private static final long SIMPAN_LAIN = 15L * 60 * 1000;
    private static final Map<String, Object[]> CACHE = new ConcurrentHashMap<>();
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static ApiSatuSehat api;

    public static final class Hasil {
        public final String status, ihs, pesan;

        Hasil(String status, String ihs, String pesan) {
            this.status = status;
            this.ihs = ihs;
            this.pesan = pesan;
        }
    }

    private SatuSehatCekIHS() {
    }

    /** Jalankan di luar thread tampilan (Swing), karena memanggil SATUSEHAT. */
    public static Hasil cekNIK(String nik) {
        nik = nik == null ? "" : nik.trim();
        if (!nik.matches("\\d{16}")) {
            return new Hasil(NIK_TIDAK_VALID, "", "NIK harus 16 angka");
        }
        Object[] simpan = CACHE.get(nik);
        if (simpan != null && System.currentTimeMillis() < (Long) simpan[1]) {
            return (Hasil) simpan[0];
        }
        Hasil hasil;
        try {
            String json;
            try {
                json = ambil(nik, false);
            } catch (HttpClientErrorException e) {
                if (e.getStatusCode().value() != 401) {
                    throw e;
                }
                json = ambil(nik, true); // token ditolak: minta token baru, ulang sekali
            }
            String ihs = "";
            for (JsonNode entri : MAPPER.readTree(json).path("entry")) {
                JsonNode res = entri.path("resource");
                for (JsonNode id : res.path("identifier")) {
                    if (SISTEM_IHS.equals(id.path("system").asText())) {
                        ihs = id.path("value").asText();
                    }
                }
                if (ihs.isEmpty()) {
                    ihs = res.path("id").asText();
                }
                if (!ihs.isEmpty()) {
                    break;
                }
            }
            hasil = ihs.isEmpty()
                    ? new Hasil(BELUM_TERDAFTAR, "", "NIK belum terdaftar di SATUSEHAT")
                    : new Hasil(TERDAFTAR, ihs, "NIK sudah terdaftar di SATUSEHAT");
        } catch (HttpClientErrorException e) {
            return new Hasil(GAGAL, "", "Gagal cek SATUSEHAT (HTTP " + e.getStatusCode().value() + ")");
        } catch (Exception e) {
            return new Hasil(GAGAL, "", "Gagal cek SATUSEHAT (" + e.getClass().getSimpleName() + ")");
        }
        CACHE.put(nik, new Object[]{hasil,
            System.currentTimeMillis() + (TERDAFTAR.equals(hasil.status) ? SIMPAN_TERDAFTAR : SIMPAN_LAIN)});
        return hasil;
    }

    private static synchronized ApiSatuSehat api(boolean baru) {
        if (api == null || baru) {
            api = new ApiSatuSehat();
        }
        return api;
    }

    private static String ambil(String nik, boolean tokenBaru) throws Exception {
        ApiSatuSehat a = api(tokenBaru);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.add("Authorization", "Bearer " + a.TokenSatuSehat());
        HttpEntity<String> req = new HttpEntity<>(headers);
        String url = koneksiDB.URLFHIRSATUSEHAT() + "/Patient?identifier=" + SISTEM_NIK + "|" + nik;
        return a.getRest().exchange(url, HttpMethod.GET, req, String.class).getBody();
    }
}
