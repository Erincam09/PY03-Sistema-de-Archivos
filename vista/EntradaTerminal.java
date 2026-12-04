package vista;

import java.awt.Color;
import java.util.List;
import javax.swing.JTextPane;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;

final class EntradaTerminal extends JTextPane {
    private final SimpleAttributeSet resalte = new SimpleAttributeSet();
    private int inicioComando;
    private int inicioMenu = -1;
    private boolean escribiendoSalida;

    EntradaTerminal(Color acento) {
        StyleConstants.setForeground(resalte, acento);
        StyleConstants.setBold(resalte, true);
        ((AbstractDocument) getDocument()).setDocumentFilter(new DocumentFilter() {
            @Override
            public void insertString(FilterBypass filtro, int posicion, String texto,
                    AttributeSet atributos) throws BadLocationException {
                replace(filtro, posicion, 0, texto, atributos);
            }

            @Override
            public void replace(FilterBypass filtro, int posicion, int longitud,
                    String texto, AttributeSet atributos) throws BadLocationException {
                if (escribiendoSalida) {
                    filtro.replace(posicion, longitud, texto, atributos);
                } else if (inicioMenu != -1) {
                    return;
                } else if (posicion >= inicioComando) {
                    String linea = texto == null ? null : texto.replaceAll("[\\r\\n]+", " ");
                    filtro.replace(posicion, longitud, linea, SimpleAttributeSet.EMPTY);
                } else if (texto != null && !texto.isEmpty()) {
                    int destino = filtro.getDocument().getLength();
                    filtro.insertString(destino, texto.replaceAll("[\\r\\n]+", " "),
                            SimpleAttributeSet.EMPTY);
                    setCaretPosition(filtro.getDocument().getLength());
                }
            }

            @Override
            public void remove(FilterBypass filtro, int posicion, int longitud)
                    throws BadLocationException {
                if (escribiendoSalida || (inicioMenu == -1 && posicion >= inicioComando)) {
                    filtro.remove(posicion, longitud);
                }
            }
        });
    }

    String comando() {
        try {
            return getDocument().getText(inicioComando, getDocument().getLength() - inicioComando).strip();
        } catch (BadLocationException error) {
            throw new IllegalStateException(error);
        }
    }

    void confirmarComando(String visible) {
        escribir(visible + "\n", inicioComando);
    }

    void mostrar(String texto) {
        escribir(texto, getDocument().getLength());
    }

    void mostrarPrompt(String prompt) {
        int posicion = getDocument().getLength();
        mostrar(prompt);
        resaltar(posicion, prompt.length());
    }

    void limpiar() {
        inicioMenu = -1;
        escribir("", 0);
    }

    void mostrarMenu(List<String> opciones, int seleccion) {
        if (inicioMenu == -1) {
            inicioMenu = inicioComando;
        }
        StringBuilder menu = new StringBuilder();
        int inicioResalte = 0;
        int largoResalte = 0;
        for (int i = 0; i < opciones.size(); i++) {
            int inicioLinea = menu.length();
            menu.append(i == seleccion ? "  ❯ " : "    ")
                    .append(opciones.get(i)).append('\n');
            if (i == seleccion) {
                inicioResalte = inicioLinea;
                largoResalte = menu.length() - inicioLinea - 1;
            }
        }
        menu.append("  ↑ ↓ Elegir   Enter Confirmar   Esc Cancelar\n");
        escribir(menu.toString(), inicioMenu);
        resaltar(inicioMenu + inicioResalte, largoResalte);
    }

    void cerrarMenu() {
        if (inicioMenu != -1) {
            escribir("", inicioMenu);
            inicioMenu = -1;
        }
    }

    private void escribir(String texto, int posicion) {
        escribiendoSalida = true;
        try {
            var documento = (AbstractDocument) getDocument();
            documento.replace(posicion, documento.getLength() - posicion, texto, SimpleAttributeSet.EMPTY);
            inicioComando = getDocument().getLength();
            setCaretPosition(inicioComando);
        } catch (BadLocationException error) {
            throw new IllegalStateException(error);
        } finally {
            escribiendoSalida = false;
        }
    }

    private void resaltar(int posicion, int longitud) {
        getStyledDocument().setCharacterAttributes(posicion, longitud, resalte, false);
    }
}
