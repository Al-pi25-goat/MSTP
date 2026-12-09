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
import java.util.HashMap;
import java.util.Locale;

public class ServerArchivio {
   private static final String VERSIONE = "HTTP/1.0";
   private static final String[][] TIPI = new String[][]{
      {"txt", "text/plain; charset=utf-8"},
      {"md", "text/markdown; charset=utf-8"},
      {"csv", "text/csv; charset=utf-8"}
   };

   public ServerArchivio() {
   }

   public static void main(String[] args) {
      try {
         ServerSocket server = new ServerSocket(3000);
         System.out.println("Server avviato sulla porta 3000");

         while(true) {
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
         BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
         PrintWriter out = new PrintWriter(new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8), true);
         String richiesta = in.readLine();
         if (richiesta != null) {
            System.out.println(richiesta);
            HashMap<String, String> intestazioni = new HashMap<>();
            boolean erroreIntestazioni = false;

            while(true) {
               String riga = in.readLine();
               if (riga == null) {
                  return;
               }

               System.out.println(riga);
               if (riga.isEmpty()) {
                  richiesta = richiesta.trim();
                  String[] parti = richiesta.split("\\s+");
                  if (parti.length != 3) {
                     inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8", "Sintassi corretta: GET /nomefile HTTP/1.0");
                     return;
                  }

                  String comando = parti[0];
                  String risorsa = parti[1];
                  String versione = parti[2];
                  if (!risorsa.startsWith("/")) {
                     inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8", "La risorsa deve iniziare con /.");
                     return;
                  }

                  if (!versione.startsWith("HTTP/")) {
                     inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8", "Formato della versione non valido.");
                     return;
                  }

                  if (!versione.equals("HTTP/1.0") && !versione.equals("HTTP/1.1")) {
                     inviaRisposta(out, 505, "Version Not Supported", "text/plain; charset=utf-8", "Versione del protocollo non supportata.");
                     return;
                  }

                  if (!comando.equals("GET")) {
                     inviaRisposta(out, 501, "Not Implemented", "text/plain; charset=utf-8", "Comando non supportato.");
                     return;
                  }

                  if (erroreIntestazioni) {
                     inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8", "Intestazione non valida.");
                     return;
                  }

                  String[] segmenti = risorsa.split("/", -1);
                  boolean risorsaValida = segmenti.length >= 2;

                  for (int i = 1; i < segmenti.length; i++) {
                     if (segmenti[i].isEmpty() || segmenti[i].contains(".") || segmenti[i].contains("\\")) {
                        risorsaValida = false;
                        break;
                     }
                  }

                  if (risorsaValida) {
                     String percorsoRelativo = risorsa.substring(1);

                     String userAgent = intestazioni.get("user-agent");
                     if (userAgent != null) {
                        System.out.println("User-Agent: " + userAgent);
                     }

                     String accept = intestazioni.get("accept");
                     boolean qualsiasiTipo = accept == null;
                     if (accept != null) {
                        String[] preferenze = accept.split(",");

                        for(String preferenza : preferenze) {
                           String mime = preferenza.split(";", 2)[0].trim();
                           if (mime.equals("*/*")) {
                              qualsiasiTipo = true;
                              break;
                           }
                        }
                     }

                     File cartella = new File("demo/documenti");
                     File file = null;
                     String tipo = "";
                     boolean fileEsistente = false;

                     for(String[] elemento : TIPI) {
                        File trovato = new File(cartella, percorsoRelativo + "." + elemento[0]);
                        if (trovato.isFile()) {
                           fileEsistente = true;
                           break;
                        }
                     }

                     if (!fileEsistente) {
                        inviaRisposta(out, 404, "Not Found", "text/plain; charset=utf-8", "Il file \"" + percorsoRelativo + "\" non esiste.");
                        return;
                     }

                     if (qualsiasiTipo) {
                        for(String[] elemento : TIPI) {
                           File trovato = new File(cartella, percorsoRelativo + "." + elemento[0]);
                           if (trovato.isFile()) {
                              file = trovato;
                              tipo = elemento[1];
                              break;
                           }
                        }
                     } else {
                        String[] preferenze = accept.split(",");

                        for(String preferenza : preferenze) {
                           String mimeRichiesto = preferenza.split(";", 2)[0].trim();

                           for(String[] elemento : TIPI) {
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
                        inviaRisposta(out, 406, "Not Acceptable", "text/plain; charset=utf-8", "Nessun formato richiesto disponibile.");
                        return;
                     }

                     byte[] dati;
                     try {
                        dati = Files.readAllBytes(file.toPath());
                     } catch (IOException e) {
                        inviaRisposta(out, 500, "Internal Server Error", "text/plain; charset=utf-8", "Errore durante la lettura del file.");
                        return;
                     }

                     String contenuto = new String(dati, StandardCharsets.UTF_8);
                     inviaRisposta(out, 200, "OK", tipo, contenuto);
                     return;
                  }

                  inviaRisposta(out, 400, "Bad Request", "text/plain; charset=utf-8", "Nome del file non valido.");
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

   public static void inviaRiga(PrintWriter out, String riga) {
      out.print(riga + "\r\n");
   }

   public static void inviaRisposta(PrintWriter out, int codice, String frase, String tipo, String contenuto) {
      byte[] dati = contenuto.getBytes(StandardCharsets.UTF_8);
      String rigaStato = VERSIONE + " " + codice + " " + frase;

      inviaRiga(out, rigaStato);
      inviaRiga(out, "Content-Type: " + tipo);
      inviaRiga(out, "Content-Length: " + dati.length);
      inviaRiga(out, "Connection: close");
      inviaRiga(out, "");
      out.print(contenuto);
      out.flush();

      System.out.println(rigaStato);
   }
}
