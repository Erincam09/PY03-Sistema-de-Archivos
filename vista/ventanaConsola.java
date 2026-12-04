package vista;

import controlador.ControladorConsola;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;

public class VentanaConsola extends JFrame {

    private static final Color FONDO = new Color(0x161B22);
    private static final Color SUPERFICIE = new Color(0x0D1117);
    private static final Color TEXTO = new Color(0xE6EDF3);
    private static final Color ACENTO = new Color(0x7EE2B8);
    private static final Color BORDE = new Color(0x30363D);
    private static final Color SELECCION = new Color(0x29473D);
    private static final Color DESLIZADOR = new Color(0x46535F);

    private static final Font FUENTE_CONSOLA =
            new Font(Font.MONOSPACED, Font.PLAIN, 15);

    private final List<Terminal> terminales = new ArrayList<>();
    private final CardLayout tarjetas = new CardLayout();
    private final JPanel areaTerminales = new JPanel(tarjetas);
    private final JPanel filaPestanas = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
    private final JScrollPane desplazamientoPestanas = new JScrollPane(filaPestanas) {
        @Override
        public Dimension getMaximumSize() {
            return filaPestanas.getPreferredSize();
        }
    };
    private Terminal activa;
    private int siguienteTerminal = 1;

    public VentanaConsola(ControladorConsola controlador) {
        super("Sistema de archivos");

        // Swing requiere quitar la decoración antes de llamar a pack().
        setUndecorated(true);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

        JPanel contenido = new JPanel(new BorderLayout(0, 12));
        contenido.setBackground(FONDO);
        contenido.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDE),
                new EmptyBorder(16, 18, 18, 18)
        ));
        setContentPane(contenido);

        JPanel consola = new JPanel(new BorderLayout(0, 5));
        consola.setBackground(FONDO);
        consola.add(crearBarraPestanas(), BorderLayout.NORTH);
        consola.add(areaTerminales, BorderLayout.CENTER);
        contenido.add(crearEncabezado(), BorderLayout.NORTH);
        contenido.add(consola, BorderLayout.CENTER);
        agregarTerminal(controlador);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent evento) {
                cerrarVentana();
            }
        });

        pack();
        setSize(960, 540);
        setLocationRelativeTo(null);
    }

    private JPanel crearBarraPestanas() {
        filaPestanas.setBackground(FONDO);
        desplazamientoPestanas.setBorder(null);
        desplazamientoPestanas.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        desplazamientoPestanas.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
        desplazamientoPestanas.setMinimumSize(new Dimension(0, 32));
        desplazamientoPestanas.getViewport().setBackground(FONDO);
        desplazamientoPestanas.addMouseWheelListener(evento ->
                desplazarPestanas(evento.getWheelRotation() * 90));

        JButton agregar = crearBoton("+", "Nueva terminal");
        agregar.addActionListener(evento -> {
            try {
                agregarTerminal(activa.controlador.nuevaTerminal());
            } catch (IOException error) {
                JOptionPane.showMessageDialog(this, error.getMessage());
            }
        });

        JButton anterior = crearBoton("‹", "Desplazar pestañas hacia la izquierda");
        JButton siguiente = crearBoton("›", "Desplazar pestañas hacia la derecha");
        anterior.addActionListener(evento -> desplazarPestanas(-120));
        siguiente.addActionListener(evento -> desplazarPestanas(120));
        JPanel flechas = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
        flechas.setOpaque(false);
        flechas.add(anterior);
        flechas.add(siguiente);
        flechas.setMaximumSize(flechas.getPreferredSize());
        flechas.setVisible(false);

        JPanel barra = new JPanel();
        barra.setLayout(new BoxLayout(barra, BoxLayout.X_AXIS));
        barra.setBackground(FONDO);
        barra.add(desplazamientoPestanas);
        barra.add(flechas);
        barra.add(agregar);
        barra.add(Box.createHorizontalGlue());

        desplazamientoPestanas.getViewport().addChangeListener(evento -> {
            var vista = desplazamientoPestanas.getViewport();
            int anchoPestanas = filaPestanas.getPreferredSize().width;
            flechas.setVisible(anchoPestanas > barra.getWidth() - agregar.getPreferredSize().width);
            anterior.setEnabled(vista.getViewPosition().x > 0);
            siguiente.setEnabled(vista.getViewPosition().x + vista.getExtentSize().width < anchoPestanas);
        });
        return barra;
    }

    private void desplazarPestanas(int distancia) {
        var vista = desplazamientoPestanas.getViewport();
        int maximo = Math.max(0, filaPestanas.getWidth() - vista.getWidth());
        int posicion = Math.max(0, Math.min(maximo, vista.getViewPosition().x + distancia));
        vista.setViewPosition(new Point(posicion, 0));
    }

    private void agregarTerminal(ControladorConsola controlador) {
        String nombre = "Terminal " + siguienteTerminal++;
        Terminal terminal = new Terminal(controlador, nombre);
        terminales.add(terminal);
        filaPestanas.add(terminal.pestana);
        areaTerminales.add(terminal, nombre);
        seleccionarTerminal(terminal);
    }

    private void seleccionarTerminal(Terminal terminal) {
        if (activa != null) {
            activa.pestana.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, BORDE));
        }
        activa = terminal;
        tarjetas.show(areaTerminales, terminal.nombre);
        terminal.pestana.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, ACENTO));
        SwingUtilities.invokeLater(() -> {
            if (activa == terminal) {
                filaPestanas.scrollRectToVisible(terminal.pestana.getBounds());
                terminal.enfocar();
            }
        });
    }

    private void cerrarTerminal(Terminal terminal) {
        seleccionarTerminal(terminal);
        if (terminal.terminarEdicion()) {
            retirarTerminal(terminal);
        }
    }

    private void cerrarVentana() {
        for (Terminal terminal : terminales) {
            seleccionarTerminal(terminal);
            if (!terminal.terminarEdicion()) {
                return;
            }
        }
        while (!terminales.isEmpty()) {
            if (!retirarTerminal(terminales.get(0))) {
                return;
            }
        }
    }

    private boolean retirarTerminal(Terminal terminal) {
        try {
            terminal.controlador.cerrar();
            int indice = terminales.indexOf(terminal);
            terminales.remove(indice);
            filaPestanas.remove(terminal.pestana);
            areaTerminales.remove(terminal);
            filaPestanas.revalidate();
            filaPestanas.repaint();
            if (terminales.isEmpty()) {
                activa = null;
                dispose();
            } else if (activa == terminal) {
                seleccionarTerminal(terminales.get(Math.max(0, indice - 1)));
            }
            return true;
        } catch (IOException error) {
            JOptionPane.showMessageDialog(this, error.getMessage());
            return false;
        }
    }

    private final class Terminal extends JPanel {
        private final ControladorConsola controlador;
        private final String nombre;
        private final JPanel pestana = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        private final JScrollPane desplazamiento;
        private final JTextField entrada;
        private final JTextArea editor;
        private final AbstractAction salirNota;

        private Terminal(ControladorConsola controlador, String nombre) {
            super(new BorderLayout(0, 8));
            this.controlador = controlador;
            this.nombre = nombre;
            setBackground(FONDO);

            JButton titulo = crearBoton(nombre, "Seleccionar " + nombre);
            titulo.setBorder(new EmptyBorder(7, 9, 7, 6));
            titulo.addActionListener(evento -> seleccionarTerminal(this));
            JButton cerrar = crearBoton("×", "Cerrar " + nombre);
            cerrar.setBorder(new EmptyBorder(7, 6, 7, 8));
            cerrar.addActionListener(evento -> cerrarTerminal(this));
            pestana.setBackground(SUPERFICIE);
            pestana.add(titulo);
            pestana.add(cerrar);

            JTextArea historial = new JTextArea(22, 70);
            historial.setEditable(false);
            historial.setBackground(SUPERFICIE);
            historial.setForeground(TEXTO);
            historial.setFont(FUENTE_CONSOLA);
            historial.setSelectionColor(SELECCION);
            historial.setSelectedTextColor(TEXTO);
            historial.setMargin(new Insets(14, 16, 14, 16));
            historial.setLineWrap(true);
            historial.setWrapStyleWord(true);

            desplazamiento = new JScrollPane(historial);
            desplazamiento.setBorder(BorderFactory.createLineBorder(BORDE));
            desplazamiento.getVerticalScrollBar().setUI(new BarraConsolaUI());
            desplazamiento.getVerticalScrollBar().setPreferredSize(new Dimension(12, 0));

            JLabel indicador = new JLabel("›");
            indicador.setForeground(ACENTO);
            indicador.setFont(FUENTE_CONSOLA.deriveFont(Font.BOLD, 22f));

            entrada = new JTextField();
            entrada.setFont(FUENTE_CONSOLA);
            entrada.setBackground(SUPERFICIE);
            entrada.setForeground(TEXTO);
            entrada.setCaretColor(ACENTO);
            entrada.setSelectionColor(SELECCION);
            entrada.setSelectedTextColor(TEXTO);
            entrada.setBorder(new EmptyBorder(10, 0, 10, 0));
            entrada.getAccessibleContext().setAccessibleName("Escribe un comando");

            JPanel barraComando = new JPanel(new BorderLayout(10, 0));
            barraComando.setBackground(SUPERFICIE);
            barraComando.setBorder(bordeEntrada(BORDE));
            barraComando.add(indicador, BorderLayout.WEST);
            barraComando.add(entrada, BorderLayout.CENTER);

            JLabel archivoNota = new JLabel();
            archivoNota.setForeground(TEXTO);
            archivoNota.setFont(FUENTE_CONSOLA.deriveFont(Font.BOLD, 14f));

            JLabel atajoNota = new JLabel("Ctrl+X");
            atajoNota.setForeground(new Color(0xA9B6C2));
            atajoNota.setFont(FUENTE_CONSOLA.deriveFont(12f));

            JButton botonSalirNota = crearBoton("Salir", "Salir del editor (Ctrl+X)");
            botonSalirNota.setForeground(ACENTO);

            JPanel accionesNota = new JPanel(new BorderLayout(10, 0));
            accionesNota.setOpaque(false);
            accionesNota.add(atajoNota, BorderLayout.WEST);
            accionesNota.add(botonSalirNota, BorderLayout.EAST);

            JPanel barraNota = new JPanel(new BorderLayout(12, 0));
            barraNota.setBackground(SUPERFICIE);
            barraNota.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(BORDE), new EmptyBorder(6, 14, 6, 8)
            ));
            barraNota.add(archivoNota, BorderLayout.CENTER);
            barraNota.add(accionesNota, BorderLayout.EAST);

            CardLayout modosBarra = new CardLayout();
            JPanel barraInferior = new JPanel(modosBarra);
            barraInferior.add(barraComando, "consola");
            barraInferior.add(barraNota, "editor");

            editor = new JTextArea();
            editor.setFont(FUENTE_CONSOLA);
            editor.setBackground(SUPERFICIE);
            editor.setForeground(TEXTO);
            editor.setCaretColor(ACENTO);
            editor.setSelectionColor(SELECCION);
            editor.setSelectedTextColor(TEXTO);
            editor.setMargin(historial.getMargin());
            editor.setLineWrap(true);
            editor.setWrapStyleWord(true);
            editor.getAccessibleContext().setAccessibleName("Editor note");

            salirNota = new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent evento) {
                    int opcion = JOptionPane.showConfirmDialog(VentanaConsola.this,
                            "¿Quieres guardar los cambios?", "note",
                            JOptionPane.YES_NO_CANCEL_OPTION);
                    if (opcion != JOptionPane.YES_OPTION && opcion != JOptionPane.NO_OPTION) {
                        return;
                    }
                    boolean guardar = opcion == JOptionPane.YES_OPTION;
                    try {
                        controlador.cerrarNota(editor.getText(), guardar);
                    } catch (IOException error) {
                        JOptionPane.showMessageDialog(VentanaConsola.this, error.getMessage(),
                                "Error al cerrar note", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    desplazamiento.setViewportView(historial);
                    modosBarra.show(barraInferior, "consola");
                    historial.append(guardar ? "Archivo guardado.\n\n" : "Edición descartada.\n\n");
                    historial.setCaretPosition(historial.getDocument().getLength());
                    entrada.requestFocusInWindow();
                }
            };
            editor.getInputMap().put(KeyStroke.getKeyStroke("ctrl X"), "salirNota");
            editor.getActionMap().put("salirNota", salirNota);
            botonSalirNota.addActionListener(salirNota);

            entrada.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent evento) {
                    barraComando.setBorder(bordeEntrada(ACENTO));
                }

                @Override
                public void focusLost(FocusEvent evento) {
                    barraComando.setBorder(bordeEntrada(BORDE));
                }
            });

            entrada.addActionListener(evento -> {
                String linea = entrada.getText().trim();
                entrada.setText("");

                if (linea.isEmpty()) {
                    return;
                }

                if (linea.equals("clear")) {
                    historial.setText("");
                    return;
                }
                if (linea.equals("exit")) {
                    cerrarTerminal(this);
                    return;
                }

                String comando = linea.split("\\s+", 2)[0];
                if (comando.equals("note")) {
                    String ruta = linea.substring(comando.length()).strip();
                    historial.append("> " + linea + "\n");
                    try {
                        editor.setText(controlador.abrirNota(ruta));
                        editor.setCaretPosition(0);
                        desplazamiento.setViewportView(editor);
                        archivoNota.setText(ruta);
                        archivoNota.setToolTipText(ruta);
                        modosBarra.show(barraInferior, "editor");
                        editor.requestFocusInWindow();
                    } catch (IOException error) {
                        historial.append("Error: " + error.getMessage() + "\n\n");
                        historial.setCaretPosition(historial.getDocument().getLength());
                    }
                    return;
                }
                boolean pideClave = comando.equals("su") || comando.equals("passwd")
                        || comando.equals("useradd") || comando.equals("format");
                historial.append("> " + (pideClave ? comando : linea) + "\n");
                historial.append(controlador.ejecutar(linea, VentanaConsola.this::pedirDato) + "\n\n");
                historial.setCaretPosition(historial.getDocument().getLength());
            });

            add(desplazamiento, BorderLayout.CENTER);
            add(barraInferior, BorderLayout.SOUTH);
        }

        private boolean terminarEdicion() {
            if (desplazamiento.getViewport().getView() == editor) {
                salirNota.actionPerformed(null);
            }
            return desplazamiento.getViewport().getView() != editor;
        }

        private void enfocar() {
            if (desplazamiento.getViewport().getView() == editor) {
                editor.requestFocusInWindow();
            } else {
                entrada.requestFocusInWindow();
            }
        }
    }

    public String pedirDato(String mensaje, boolean oculta) {
        if (!oculta) {
            return JOptionPane.showInputDialog(this, mensaje);
        }

        JPasswordField campo = new JPasswordField(20);
        int opcion = JOptionPane.showConfirmDialog(this, campo, mensaje,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        char[] clave = campo.getPassword();
        campo.setText("");
        try {
            return opcion == JOptionPane.OK_OPTION ? new String(clave) : null;
        } finally {
            Arrays.fill(clave, '\0');
        }
    }

    private JPanel crearEncabezado() {
        JLabel titulo = new JLabel("Sistema de archivos");
        titulo.setForeground(TEXTO);
        titulo.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));

        JButton configuracion = crearBoton("Configuración", "Configuración");
        configuracion.setEnabled(false);

        JButton minimizar = crearBoton("−", "Minimizar");
        minimizar.addActionListener(evento -> setState(JFrame.ICONIFIED));

        JButton cerrar = crearBoton("×", "Cerrar");
        cerrar.addActionListener(evento ->
                dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));

        for (JButton boton : new JButton[]{minimizar, cerrar}) {
            boton.setPreferredSize(new Dimension(34, 32));
            boton.setFont(boton.getFont().deriveFont(Font.BOLD, 16f));
            boton.setBorder(new EmptyBorder(0, 0, 0, 0));
        }

        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        acciones.setOpaque(false);
        acciones.add(configuracion);
        acciones.add(minimizar);
        acciones.add(cerrar);

        JPanel encabezado = new JPanel(new BorderLayout(12, 0));
        encabezado.setBackground(SUPERFICIE);
        encabezado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDE),
                new EmptyBorder(5, 10, 5, 4)
        ));
        encabezado.add(titulo, BorderLayout.WEST);
        encabezado.add(acciones, BorderLayout.EAST);

        MouseAdapter arrastrar = new MouseAdapter() {
            private Point origenRaton;
            private Point origenVentana;

            @Override
            public void mousePressed(MouseEvent evento) {
                if (SwingUtilities.isLeftMouseButton(evento)) {
                    origenRaton = evento.getLocationOnScreen();
                    origenVentana = getLocation();
                }
            }

            @Override
            public void mouseDragged(MouseEvent evento) {
                if (origenRaton == null) {
                    return;
                }

                Point posicion = evento.getLocationOnScreen();
                setLocation(
                        origenVentana.x + posicion.x - origenRaton.x,
                        origenVentana.y + posicion.y - origenRaton.y
                );
            }

            @Override
            public void mouseReleased(MouseEvent evento) {
                if (SwingUtilities.isLeftMouseButton(evento)) {
                    origenRaton = null;
                }
            }
        };

        titulo.addMouseListener(arrastrar);
        titulo.addMouseMotionListener(arrastrar);
        encabezado.addMouseListener(arrastrar);
        encabezado.addMouseMotionListener(arrastrar);

        return encabezado;
    }

    private JButton crearBoton(String texto, String nombre) {
        JButton boton = new JButton(texto);
        boton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        boton.setBackground(SUPERFICIE);
        boton.setForeground(TEXTO);
        boton.setToolTipText(nombre);
        boton.getAccessibleContext().setAccessibleName(nombre);
        boton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDE, 1, true),
                new EmptyBorder(6, 11, 6, 11)
        ));
        return boton;
    }

    private Border bordeEntrada(Color color) {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(color),
                new EmptyBorder(0, 14, 0, 14)
        );
    }

    private static final class BarraConsolaUI extends BasicScrollBarUI {

        @Override
        protected void paintTrack(Graphics g, JComponent componente, Rectangle zona) {
            g.setColor(SUPERFICIE);
            g.fillRect(zona.x, zona.y, zona.width, zona.height);
        }

        @Override
        protected void paintThumb(Graphics g, JComponent componente, Rectangle zona) {
            if (zona.width <= 6 || zona.height <= 4 || !scrollbar.isEnabled()) {
                return;
            }

            Graphics2D pincel = (Graphics2D) g.create();
            try {
                pincel.setRenderingHint(
                        RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON
                );
                pincel.setColor(isDragging || isThumbRollover() ? ACENTO : DESLIZADOR);
                pincel.fillRoundRect(
                        zona.x + 3, zona.y + 2,
                        zona.width - 6, zona.height - 4,
                        6, 6
                );
            } finally {
                pincel.dispose();
            }
        }

        @Override
        protected JButton createDecreaseButton(int orientacion) {
            return crearBotonOculto();
        }

        @Override
        protected JButton createIncreaseButton(int orientacion) {
            return crearBotonOculto();
        }

        private JButton crearBotonOculto() {
            JButton boton = new JButton();
            boton.setPreferredSize(new Dimension(0, 0));
            boton.setFocusable(false);
            return boton;
        }
    }
}
