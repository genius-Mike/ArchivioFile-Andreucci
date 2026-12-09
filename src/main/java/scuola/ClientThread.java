package scuola;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class ClientThread extends Thread {
    Socket s;
    BufferedReader in;
    PrintWriter out;
    File cartella = null;
    File file = null;
    boolean stampa = true;
    String errore, messaggio, versioneProtocollo;
    int lenRichiesta = 3;
    String[][] TIPI = {
            { "txt", "text/plain; charset=utf-8" },
            { "md", "text/markdown; charset=utf-8" },
            { "csv", "text/csv; charset=utf-8" },
    };

    public ClientThread(Socket s) {
        this.s = s;
        versioneProtocollo = "ARCH/1.0";
    }

    public void run() {
        try {
            out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            List<String> estensioni = new ArrayList<>();

            // LETTURA INPUT
            HashMap<String, String> intestazioni = new HashMap<>();
            while (true) {
                String tmp = in.readLine();
                if(tmp.equals("")){
                    break;
                }
                if(tmp.equals(null)) {
                    stampa = false;
                    return;
                }
                if(intestazioni.isEmpty()){
                    intestazioni.put("GET", tmp);
                }else{
                    String[] partiIntestazione = tmp.trim().split("\\s+");
                    intestazioni.put(partiIntestazione[0], partiIntestazione[1]);
                }
            }

            // CONTROLLO BASE INPUT: VUOTO
            if (intestazioni.get("GET").trim().isEmpty()) {
                errore = "400 Bad Request";
                messaggio = "Input vuoto";
                return;
            }

            // CONTROLLO BASE INPUT: COMANDO + NUMERO PARTI
            String[] parti = intestazioni.get("GET").trim().split("\\s+");

            if (!parti[0].equals("LEGGI")) {
                errore = "501 Not Implemented";
                messaggio = "Comando non implementato";
                return;
            }
            if (parti.length != lenRichiesta) {
                errore = "400 Bad Request";
                messaggio = "Numero di parametri errato";
                return;
            }
            
            // CONTROLLO VERSIONE
            String versioneInput = parti[2];
            if(!versioneInput.contains("ARCH/")){
                errore = "400 Bad Request";
                messaggio = "Versione sconosciuta";
                return;
            }else if(!versioneInput.equals("ARCH/1.0")){
                errore = "505 Version Not Supported";
                messaggio = "Versione del protocollo non supportata";
                return;
            }

            // CONTROLLO NOME FILE
            String nomeFile = parti[1];
            if (!nomeFile.startsWith("/") || nomeFile.contains("\\")
                    || nomeFile.contains("..")) {
                errore = "400 Bad Request";
                messaggio = "Input non valido";
                return;
            }
            
            // CONTROLLO ESTENSIONE
            for (String tmp[] : TIPI) {
                estensioni.add(tmp[0]);
            }
            String estensione = leggiEstensione(nomeFile, estensioni);
            if (estensione.equals(".null")) {
                errore = "400 Bad Request";
                messaggio = "Input con estensione non valido";
                return;
            }
            if (estensione.equals(".notfound")) {
                errore = "404 Not Found";
                messaggio = "Il file '" + nomeFile + "' non esiste";
                return;
            }
            System.out.println(nomeFile);
            // STAMPA RISULTATO
            controlloFinaleFile(estensione);
            stampa = false;
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            if (stampa) {
                stampaErrori(errore, messaggio);
            }
            terminaConnessione();
        }
    }

    // TROVARE FILE NELLA CARTELLA
    public boolean collegamentoCartella(String nomeFile) {
        cartella = new File("documenti");
        file = new File(cartella, nomeFile);

        System.out.println(file.getAbsolutePath()); // Utile durante le prove
        boolean presente = file.isFile();
        return presente;
    }

    // TROVARE ESTENSIONE FILE
    public String leggiEstensione(String nomeFile, List<String> estensioni) {
        for (String estensione : estensioni) {
            String nomeFileCompleto = nomeFile + "." + estensione;
            if (collegamentoCartella(nomeFileCompleto)) {
                return estensione;
            } else {
                if (collegamentoCartella(nomeFile)) {
                    return ".null";
                }
                continue;
            }
        }
        return ".notfound";
    }

    // LETTURA FINALE DEL FILE
    public void stampaRisultato(String estensione, Object[] datiContenuto) {
        out.println(versioneProtocollo + " " + datiContenuto[0]);
        out.println("Content-Type: " + estensione);
        out.println("Content-Lenght: " + datiContenuto[1]);
        out.println(); // Riga vuota

        out.print(datiContenuto[2]);
        out.flush();

    }

    // CONTROLLO INTEGRITA FILE
    public void controlloFinaleFile(String estensione) {
        try {
            byte[] dati = Files.readAllBytes(file.toPath());
            String contenuto = new String(dati, StandardCharsets.UTF_8);
            estensione = convertiEstensioneOutput(estensione);
            Object[] datiContenuto = { "200 OK", dati.length, contenuto };
            stampaRisultato(estensione, datiContenuto);
        } catch (IOException e) {
            stampaErrori("500 Internal Server Error", "Internal Server Error");
        }
    }

    public void stampaErrori(String errore, String messaggio) {
        byte[] dati = messaggio.getBytes(StandardCharsets.UTF_8);
        String contenuto = new String(dati, StandardCharsets.UTF_8);
        String estensione = convertiEstensioneOutput("txt");
        Object[] datiContenuto = { errore, dati.length, contenuto };
        stampaRisultato(estensione, datiContenuto);
    }

    // CONVERSIONE STAMPA DELL'ESTENSIONE
    public String convertiEstensioneOutput(String estensione) {
        for (String[] tmp : TIPI) {
            if (estensione.equals(tmp[0])) {
                return tmp[1];
            } else {
                continue;
            }
        }
        return "ERR TYPE";
    }

    // TERMINARE LA CONNESSIONE
    public void terminaConnessione() {
        try {
            s.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
