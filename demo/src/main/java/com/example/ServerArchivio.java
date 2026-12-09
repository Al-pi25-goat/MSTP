package com.example;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;

public class ServerArchivio {
    private static final String VERSIONE = "HTTP/1.0";
    private static final String[][] TIPI = new String[][] {
            { "txt", "text/plain; charset=utf-8" },
            { "md", "text/markdown; charset=utf-8" },
            { "csv", "text/csv; charset=utf-8" },
            { "html", "text/html; charset=utf-8" }
    };

    public ServerArchivio() {
    }

    public static void main(String[] args) {
        try {
            ServerSocket server = new ServerSocket(3000);
            System.out.println("Server avviato sulla porta 3000");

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

    public static void gestisciClient(Socket client) throws IOException {
        try {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8),
                    true);
            String richiesta = in.readLine();
            if (richiesta != null) {
                System.out.println(richiesta);
                HashMap<String, String> intestazioni = new HashMap<>();
                boolean erroreIntestazioni = false;

                while (true) {
                    String riga = in.readLine();
                    if (riga == null) {
                        return;
                    }

                    System.out.println(riga);
                    if (riga.isEmpty()) {
                        richiesta = richiesta.trim();
                        String[] parti = richiesta.split("\\s+");
                        if (parti.length != 3) {
                            inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                    "Sintassi corretta: GET /nomefile HTTP/1.0", true, null);
                            return;
                        }

                        String comando = parti[0];
                        String risorsa = parti[1];
                        String versione = parti[2];
                        if (!risorsa.startsWith("/")) {
                            inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                    "La risorsa deve iniziare con /.", true, null);
                            return;
                        }

                        if (!versione.startsWith("HTTP/")) {
                            inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                    "Formato della versione non valido.", true, null);
                            return;
                        }

                        if (!versione.equals("HTTP/1.0") && !versione.equals("HTTP/1.1")) {
                            inviaRisposta(out, 505, "Version Not Supported", "text/plain; charset=utf-8",
                                    "Versione del protocollo non supportata.", true, null);
                            return;
                        }

                        if (!comando.equals("GET") && !comando.equals("HEAD") && !comando.equals("PUT")) {
                            inviaRisposta(out, 501, "Not Implemented", "text/plain; charset=utf-8",
                                    "Comando non supportato.", true, null);
                            return;
                        }

                        if (erroreIntestazioni) {
                            inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                    "Intestazione non valida.", true, null);
                            return;
                        }

                        boolean isRoot = risorsa.equals("/");
                        boolean risorsaValida = true;

                        if (!isRoot) {
                            String[] segmenti = risorsa.split("/", -1);
                            risorsaValida = segmenti.length >= 2;

                            for (int i = 1; i < segmenti.length; i++) {
                                if (segmenti[i].isEmpty() || segmenti[i].contains(".") || segmenti[i].contains("\\")) {
                                    risorsaValida = false;
                                    break;
                                }
                            }
                        }

                        if (!risorsaValida) {
                            inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                    "Nome del file non valido.", true, null);
                            return;
                        }

                        String percorsoRelativo = risorsa.substring(1);
                        File cartella = new File("demo/documenti");

                        if (comando.equals("PUT")) {
                            if (isRoot) {
                                inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                        "Nome del file non valido.", true, null);
                                return;
                            }

                            String contentLengthStr = intestazioni.get("content-length");
                            if (contentLengthStr == null) {
                                inviaRisposta(out, 411, "Length Required", "text/plain; charset=utf-8",
                                        "Content-Length mancante.", true, null);
                                return;
                            }

                            int lunghezza;
                            try {
                                lunghezza = Integer.parseInt(contentLengthStr.trim());
                                if (lunghezza < 0) {
                                    inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                            "Content-Length negativo.", true, null);
                                    return;
                                }
                            } catch (NumberFormatException e) {
                                inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                        "Content-Length non numerico.", true, null);
                                return;
                            }

                            String contentType = intestazioni.get("content-type");
                            if (contentType == null) {
                                inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                        "Content-Type mancante.", true, null);
                                return;
                            }

                            String mimeRichiesto = contentType.split(";", 2)[0].trim();
                            String estensione = null;
                            for (String[] elemento : TIPI) {
                                String mimeDisponibile = elemento[1].split(";", 2)[0].trim();
                                if (mimeRichiesto.equalsIgnoreCase(mimeDisponibile)) {
                                    estensione = elemento[0];
                                    break;
                                }
                            }

                            if (estensione == null) {
                                inviaRisposta(out, 415, "Unsupported Media Type", "text/plain; charset=utf-8",
                                        "Tipo di file non supportato.", true, null);
                                return;
                            }

                            File destinazione = new File(cartella, percorsoRelativo + "." + estensione);
                            File cartellaPadre = destinazione.getParentFile();
                            if (cartellaPadre == null || !cartellaPadre.isDirectory()) {
                                inviaRisposta(out, 404, "Not Found", "text/plain; charset=utf-8",
                                        "Cartella di destinazione inesistente.", true, null);
                                return;
                            }

                            StringBuilder corpo = new StringBuilder();
                            int byteLetti = 0;
                            while (byteLetti < lunghezza) {
                                int c = in.read();
                                if (c == -1) {
                                    break;
                                }
                                corpo.append((char) c);
                                byteLetti += String.valueOf((char) c).getBytes(StandardCharsets.UTF_8).length;
                            }

                            if (byteLetti < lunghezza) {
                                inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8",
                                        "Contenuto più corto del previsto.", true, null);
                                return;
                            }

                            boolean esistevaGia = destinazione.isFile();
                            try {
                                Files.write(destinazione.toPath(), corpo.toString().getBytes(StandardCharsets.UTF_8));
                            } catch (IOException e) {
                                inviaRisposta(out, 500, "Internal Server Error", "text/plain; charset=utf-8",
                                        "Errore durante il salvataggio del file.", true, null);
                                return;
                            }

                            if (esistevaGia) {
                                inviaRisposta(out, 200, "OK", "text/plain; charset=utf-8", "File aggiornato.", true,
                                        null);
                            } else {
                                inviaRisposta(out, 201, "Created", "text/plain; charset=utf-8", "File creato.", true,
                                        null);
                            }
                            return;
                        }

                        boolean inviaCorpo = comando.equals("GET");

                        String userAgent = intestazioni.get("user-agent");
                        if (userAgent != null) {
                            System.out.println("User-Agent: " + userAgent);
                        }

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
                        File dirRichiesta = isRoot ? cartella : new File(cartella, percorsoRelativo);
                        if (dirRichiesta.isDirectory()) {
                            boolean accettaHtml = qualsiasiTipo;
                            if (!accettaHtml && accept != null) {
                                String[] preferenze = accept.split(",");
                                for (String preferenza : preferenze) {
                                    String mime = preferenza.split(";", 2)[0].trim();
                                    if (mime.equalsIgnoreCase("text/html")) {
                                        accettaHtml = true;
                                        break;
                                    }
                                }
                            }
                            if (!accettaHtml) {
                                inviaRisposta(out, 406, "Not Acceptable", "text/plain; charset=utf-8",
                                        "Nessun formato richiesto disponibile.", inviaCorpo, null);
                                return;
                            }
                            File indexHtml = new File(dirRichiesta, "index.html");
                            if (indexHtml.isFile()) {
                                DateTimeFormatter formato = DateTimeFormatter.RFC_1123_DATE_TIME;
                                String lastModified = formato
                                        .format(Instant.ofEpochMilli(indexHtml.lastModified()).atZone(ZoneOffset.UTC));
                                String ifModifiedSince = intestazioni.get("if-modified-since");
                                if (ifModifiedSince != null) {
                                    try {
                                        Instant dataRichiesta = ZonedDateTime.parse(ifModifiedSince, formato)
                                                .toInstant();
                                        boolean nonModificato = indexHtml.lastModified() / 1000 <= dataRichiesta
                                                .getEpochSecond();
                                        if (nonModificato) {
                                            inviaRisposta(out, 304, "Not Modified", null, "", false, lastModified);
                                            return;
                                        }
                                    } catch (DateTimeParseException e) {
                                    }
                                }
                                byte[] dati;
                                try {
                                    dati = Files.readAllBytes(indexHtml.toPath());
                                } catch (IOException e) {
                                    inviaRisposta(out, 500, "Internal Server Error", "text/plain; charset=utf-8",
                                            "Errore durante la lettura del file.", inviaCorpo, null);
                                    return;
                                }
                                String contenuto = new String(dati, StandardCharsets.UTF_8);
                                inviaRisposta(out, 200, "OK", "text/html; charset=utf-8", contenuto, inviaCorpo,
                                        lastModified);
                                return;
                            }
                            String html = generaIndiceHtml(dirRichiesta, risorsa);
                            inviaRisposta(out, 200, "OK", "text/html; charset=utf-8", html, inviaCorpo, null);
                            return;
                        }
                        File file = null;
                        String tipo = "";
                        boolean fileEsistente = false;
                        for (String[] elemento : TIPI) {
                            File trovato = new File(cartella, percorsoRelativo + "." + elemento[0]);
                            if (trovato.isFile()) {
                                fileEsistente = true;
                                break;
                            }
                        }
                        if (!fileEsistente) {
                            inviaRisposta(out, 404, "Not Found", "text/plain; charset=utf-8",
                                    "Il file " + percorsoRelativo + " non esiste.", inviaCorpo, null);
                            return;
                        }
                        if (qualsiasiTipo) {
                            for (String[] elemento : TIPI) {
                                File trovato = new File(cartella, percorsoRelativo + "." + elemento[0]);
                                if (trovato.isFile()) {
                                    file = trovato;
                                    tipo = elemento[1];
                                    break;
                                }
                            }
                        } else {
                            String[] preferenze = accept.split(",");
                            for (String preferenza : preferenze) {
                                String mimeRichiesto = preferenza.split(";", 2)[0].trim();
                                for (String[] elemento : TIPI) {
                                    String mimeDisponibile = elemento[1].split(";", 2)[0].trim();
                                    if (mimeRichiesto.equalsIgnoreCase(mimeDisponibile)) {
                                        File trovato = new File(cartella, percorsoRelativo + "." + elemento[0]);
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
                        if (file == null) {
                            inviaRisposta(out, 406, "Not Acceptable", "text/plain; charset=utf-8",
                                    "Nessun formato richiesto disponibile.", inviaCorpo, null);
                            return;
                        }
                        DateTimeFormatter formato = DateTimeFormatter.RFC_1123_DATE_TIME;
                        String lastModified = formato
                                .format(Instant.ofEpochMilli(file.lastModified()).atZone(ZoneOffset.UTC));
                        String ifModifiedSince = intestazioni.get("if-modified-since");
                        if (ifModifiedSince != null) {
                            try {
                                Instant dataRichiesta = ZonedDateTime.parse(ifModifiedSince, formato).toInstant();
                                boolean nonModificato = file.lastModified() / 1000 <= dataRichiesta.getEpochSecond();
                                if (nonModificato) {
                                    inviaRisposta(out, 304, "Not Modified", null, "", false, lastModified);
                                    return;
                                }
                            } catch (DateTimeParseException e) {
                            }
                        }
                        byte[] dati;
                        try {
                            dati = Files.readAllBytes(file.toPath());
                        } catch (IOException e) {
                            inviaRisposta(out, 500, "Internal Server Error", "text/plain; charset=utf-8",
                                    "Errore durante la lettura del file.", inviaCorpo, null);
                            return;
                        }
                        String contenuto = new String(dati, StandardCharsets.UTF_8);
                        inviaRisposta(out, 200, "OK", tipo, contenuto, inviaCorpo, lastModified);
                        return;
                    }
                    int posizione = riga.indexOf(":");
                    if (posizione == -1) {
                        erroreIntestazioni = true;
                    } else {
                        String nome = riga.substring(0, posizione).toLowerCase(Locale.ROOT);
                        String valore = riga.substring(posizione + 1).trim();
                        intestazioni.put(nome, valore);
                    }
                }
            }
        } finally {
            client.close();
        }
    }

    public static String generaIndiceHtml(File dir, String risorsa) {
        StringBuilder html = new StringBuilder();
        html.append("\n");
        html.append("\n");
        html.append("<meta charset='utf-8'>Archivio ").append(risorsa).append("\n");
        html.append("\n");
        html.append("  Archivio ").append(risorsa).append("\n");
        html.append("  \n");
        File[] elementi = dir.listFiles();
        if (elementi != null) {
            Arrays.sort(elementi);
            String prefisso = risorsa.equals("/") ? "" : risorsa;
            for (File f : elementi) {
                if (f.isDirectory()) {
                    String nome = f.getName();
                    html.append("    <a href='').append(prefisso).append('/').append(nome).append(''>")
                            .append(nome).append("/\n");
                }
            }
            for (File f : elementi) {
                if (f.isFile()) {
                    String nomeCompleto = f.getName();
                    int punto = nomeCompleto.lastIndexOf('.');
                    if (punto > 0) {
                        String nomeSenzaEst = nomeCompleto.substring(0, punto);
                        String est = nomeCompleto.substring(punto + 1);
                        boolean supportato = false;
                        for (String[] tipo : TIPI) {
                            if (tipo[0].equalsIgnoreCase(est)) {
                                supportato = true;
                                break;
                            }
                        }
                        if (supportato) {
                            html.append("<a href='').append(prefisso).append('/').append(nomeSenzaEst).append(''>")
                                    .append(nomeSenzaEst).append(" (").append(est).append(", ").append(f.length())
                                    .append(" byte)\n");
                        }
                    }
                }
            }
        }
        html.append("  \n");
        if (!risorsa.equals("/")) {
            html.append("<a href='/'>Torna all'inizio\n");
        }
        html.append("\n");
        html.append("\n");
        return html.toString();
    }

    public static void inviaRiga(PrintWriter out, String riga) {
        out.print(riga + "\r\n");
    }

    public static void inviaRisposta(PrintWriter out, int codice, String frase, String tipo, String contenuto,
            boolean inviaCorpo, String lastModified) {
        byte[] dati = contenuto.getBytes(StandardCharsets.UTF_8);
        String rigaStato = VERSIONE + " " + codice + " " + frase;
        inviaRiga(out, rigaStato);
        if (codice != 304) {
            inviaRiga(out, "Content-Type: " + tipo);
            inviaRiga(out, "Content-Length: " + dati.length);
        }
        if (lastModified != null) {
            inviaRiga(out, "Last-Modified: " + lastModified);
        }
        inviaRiga(out, "Connection: close");
        inviaRiga(out, "");
        if (inviaCorpo) {
            out.print(contenuto);
        }
        out.flush();
        System.out.println(rigaStato);
    }
}