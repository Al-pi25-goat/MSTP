package com.example;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Locale;

public class ServerArchivio {

    //VERSIONE DEL PROTOCOLLO
    private static final String VERSIONE = "ARCH/1.0";

    // ESTENSIONI E TIPI MIME
    private static final String[][] TIPI = {
        {"txt", "text/plain; charset=utf-8"},
        {"md", "text/markdown; charset=utf-8"},
        {"csv", "text/csv; charset=utf-8"}
    };

    public static void main(String[] args) {

        // AVVIO DEL SERVER
        try {
            ServerSocket server = new ServerSocket(3000);

            System.out.println("Server avviato sulla porta 3000");

            // ACCETTAZIONE DELLE CONNESSIONI
            while (true) {

                Socket client = server.accept();

                try {
                    gestisciClient(client);
                } catch (IOException e) {
                    System.out.println("Errore client: " + e.getMessage());
                }
            }

        } catch (IOException e) {
            System.out.println("Errore server: " + e.getMessage());
        }
    }

    // GESTIONE DEL CLIENT
    public static void gestisciClient(Socket client) throws IOException {

        try {

            // CREAZIONE DEGLI STREAM
            BufferedReader in = new BufferedReader(
                new InputStreamReader(
                    client.getInputStream(),
                    StandardCharsets.UTF_8
                )
            );

            PrintWriter out = new PrintWriter(
                new OutputStreamWriter(
                    client.getOutputStream(),
                    StandardCharsets.UTF_8
                ), true
            );

            // RICEZIONE DELLA RICHIESTA
            String richiesta = in.readLine();

            if (richiesta == null) {
                return;
            }

            System.out.println(richiesta);


            //TAPPA 7: LETTURA DELLE INTESTAZIONI
            HashMap<String, String> intestazioni = new HashMap<>();

            String riga;
            boolean erroreIntestazioni = false;

            while (true) {
                riga = in.readLine();

                if (riga == null) {
                    return;
                }

                System.out.println(riga);

                if(riga.isEmpty()){
                    break;
                }

                int posizione = riga.indexOf(":");

                if(posizione == -1) {
                    erroreIntestazioni = true;
                    continue;
                }

                String nome = riga.substring(0, posizione).toLowerCase(Locale.ROOT);

                String valore = riga.substring(posizione + 1).trim();

                intestazioni.put(nome, valore);
            }

            richiesta = richiesta.trim();
            String[] parti = richiesta.split("\\s+");

            // CONTROLLO DEL NUMERO DI PARTI
            if (parti.length != 3) {
                inviaRisposta(out, 400, "Bad Request",
                    "text/plain; charset=utf-8",
                    "Sintassi corretta: LEGGI /nomefile ARCH/1.0");
                return;
            }

            String comando = parti[0];
            String risorsa = parti[1];
            String versione = parti[2];

            // CONTROLLO DELLA RISORSA
            if (!risorsa.startsWith("/")) {
                inviaRisposta(out, 400, "Bad Request",
                    "text/plain; charset=utf-8",
                    "La risorsa deve iniziare con /.");
                return;
            }

            // CONTROLLO DEL FORMATO DELLA VERSIONE
            if (!versione.startsWith("ARCH/")) {
                inviaRisposta(out, 400, "Bad Request",
                    "text/plain; charset=utf-8",
                    "Formato della versione non valido.");
                return;
            }

            // CONTROLLO DELLA VERSIONE SUPPORTATA
            if (!versione.equals(VERSIONE)) {
                inviaRisposta(out, 505, "Version Not Supported",
                    "text/plain; charset=utf-8",
                    "Versione del protocollo non supportata.");
                return;
            }

            // CONTROLLO DEL COMANDO
            if (!comando.equals("LEGGI")) {
                inviaRisposta(out, 501, "Not Implemented",
                    "text/plain; charset=utf-8",
                    "Comando non supportato.");
                return;
            }

            // CONTROLLO DELLE INTESTAZIONI
            if (erroreIntestazioni) {
                inviaRisposta(out, 400, "Bad Request",
                    "text/plain; charset=utf-8",
                    "Intestazione non valida.");
                return;
            }

            // RIMOZIONE DELLA / INIZIALE
            String nomeFile = risorsa.substring(1);

            // CONTROLLO DEL NOME DEL FILE
            if (nomeFile.isEmpty() ||
                nomeFile.contains(".") ||
                nomeFile.contains("/") ||
                nomeFile.contains("\\")) {

                inviaRisposta(out, 400, "Bad Request",
                    "text/plain; charset=utf-8",
                    "Nome del file non valido.");
                return;
            }

            // GESTIONE USER-AGENT
            String userAgent = intestazioni.get("user-agent");

            if (userAgent != null) {
                System.out.println("User-Agent: " + userAgent);
            }

            // GESTIONE ACCEPT
            String accept = intestazioni.get("accept");

            boolean qualsiasiTipo = accept == null;

            if (accept != null) {

                String[] preferenze = accept.split(",");

                for (String preferenza : preferenze) {

                    String mime = preferenza.split(";", 2)[0].trim();

                    if (mime.equals("*/*")) {
                        qualsiasiTipo = true;
                        break;
                    }
                }
            }

            // RICERCA DEL FILE
            File cartella = new File("demo/documenti");

            File file = null;
            String tipo = "";

            boolean fileEsistente = false;

            // CONTROLLO DELL'ESISTENZA DELLA RISORSA
            for (String[] elemento : TIPI) {

                File trovato = new File(
                    cartella, nomeFile + "." + elemento[0]
                );

                if (trovato.isFile()) {
                    fileEsistente = true;
                    break;
                }
            }

            if (!fileEsistente) {
                inviaRisposta(out, 404, "Not Found",
                    "text/plain; charset=utf-8",
                    "Il file \"" + nomeFile + "\" non esiste.");
                return;
            }

            // RICERCA NELL'ORDINE DEL SERVER
            if (qualsiasiTipo) {

                for (String[] elemento : TIPI) {

                    File trovato = new File(
                        cartella, nomeFile + "." + elemento[0]
                    );

                    if (trovato.isFile()) {
                        file = trovato;
                        tipo = elemento[1];
                        break;
                    }
                }

            } else {

                // RICERCA NELL'ORDINE PREFERITO DAL CLIENT
                String[] preferenze = accept.split(",");

                for (String preferenza : preferenze) {

                    String mimeRichiesto =
                        preferenza.split(";", 2)[0].trim();

                    for (String[] elemento : TIPI) {

                        String mimeDisponibile =
                            elemento[1].split(";", 2)[0].trim();

                        if (mimeRichiesto.equalsIgnoreCase(mimeDisponibile)) {

                            File trovato = new File(
                                cartella, nomeFile + "." + elemento[0]
                            );

                            if (trovato.isFile()) {
                                file = trovato;
                                tipo = elemento[1];
                                break;
                            }
                        }
                    }

                    if (file != null) {
                        break;
                    }
                }
            }

            // NESSUN FORMATO ACCETTABILE
            if (file == null) {
                inviaRisposta(out, 406, "Not Acceptable",
                    "text/plain; charset=utf-8",
                    "Nessun formato richiesto disponibile.");
                return;
            }

            // LETTURA DEL FILE IN MEMORIA
            byte[] dati;

            try {
                dati = Files.readAllBytes(file.toPath());

            } catch (IOException e) {
                inviaRisposta(out, 500, "Internal Server Error",
                    "text/plain; charset=utf-8",
                    "Errore durante la lettura del file.");
                return;
            }

            // CONVERSIONE DEI BYTE IN TESTO
            String contenuto = new String(
                dati, StandardCharsets.UTF_8
            );

            // INVIO DELLA RISPOSTA CORRETTA
            inviaRisposta(out, 200, "OK", tipo, contenuto);

        } finally {

            // CHIUSURA DELLA CONNESSIONE
            client.close();
        }
    }

    // INVIO DELLA RISPOSTA COMPLETA
    public static void inviaRisposta(
        PrintWriter out,
        int codice,
        String frase,
        String tipo,
        String contenuto
    ) {

        byte[] dati = contenuto.getBytes(StandardCharsets.UTF_8);

        // INVIO DELLO STATO E DELLE INTESTAZIONI
        out.println(VERSIONE + " " + codice + " " + frase);
        out.println("Content-Type: " + tipo);
        out.println("Content-Length: " + dati.length);
        out.println();

        // INVIO DEL CONTENUTO
        out.print(contenuto);
        out.flush();

        // REGISTRO DEL SERVER
        System.out.println(VERSIONE + " " + codice + " " + frase);
    }
}