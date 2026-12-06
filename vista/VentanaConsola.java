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
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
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
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.text.DefaultEditorKit;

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
    private Rectangle limitesRestaurados;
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
                mostrarError("No se pudo abrir la terminal", error.getMessage());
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
            mostrarError("No se pudo cerrar la terminal", error.getMessage());
            return false;
        }
    }

    private final class Terminal extends JPanel {
        private final ControladorConsola controlador;
        private final String nombre;
        private final JPanel pestana = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        private final JScrollPane desplazamiento;
        private final EntradaTerminal historial = new EntradaTerminal(ACENTO);
        private final JTextArea editor;
        private final AbstractAction salirNota;
        private int opcionFormato;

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

            historial.setCaretColor(ACENTO);
            historial.getAccessibleContext().setAccessibleName("Terminal");
            historial.setBackground(SUPERFICIE);
            historial.setForeground(TEXTO);
            historial.setFont(FUENTE_CONSOLA);
            historial.setSelectionColor(SELECCION);
            historial.setSelectedTextColor(TEXTO);
            historial.setMargin(new Insets(14, 16, 14, 16));

            desplazamiento = new JScrollPane(historial);
            desplazamiento.setBorder(BorderFactory.createLineBorder(BORDE));
            desplazamiento.getVerticalScrollBar().setUI(new BarraConsolaUI());
            desplazamiento.getVerticalScrollBar().setPreferredSize(new Dimension(12, 0));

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

            barraNota.setVisible(false);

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
                    int opcion = mostrarDialogo("Cerrar note", "¿Quieres guardar los cambios?",
                            null, "Guardar", "Descartar", "Cancelar");
                    if (opcion != 0 && opcion != 1) {
                        return;
                    }
                    boolean guardar = opcion == 0;
                    try {
                        controlador.cerrarNota(editor.getText(), guardar);
                    } catch (IOException error) {
                        mostrarError("Error al cerrar note", error.getMessage());
                        return;
                    }
                    desplazamiento.setViewportView(historial);
                    barraNota.setVisible(false);
                    historial.mostrar(guardar ? "Archivo guardado.\n\n" : "Edición descartada.\n\n");
                    historial.mostrarPrompt(controlador.prompt());
                    historial.requestFocusInWindow();
                }
            };
            editor.getInputMap().put(KeyStroke.getKeyStroke("ctrl X"), "salirNota");
            editor.getActionMap().put("salirNota", salirNota);
            botonSalirNota.addActionListener(salirNota);

            historial.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "ejecutarComando");
            historial.getActionMap().put("ejecutarComando", new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent evento) {
                    ejecutarComando(archivoNota, barraNota);
                }
            });
            vincularFlecha("UP", DefaultEditorKit.upAction, -1);
            vincularFlecha("DOWN", DefaultEditorKit.downAction, 1);
            historial.getInputMap().put(KeyStroke.getKeyStroke("ESCAPE"), "cancelarFormato");
            historial.getActionMap().put("cancelarFormato", new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent evento) {
                    if (controlador.configurandoDisco()) {
                        responderFormato("cancelar");
                    }
                }
            });

            historial.mostrarPrompt(controlador.prompt());
            add(desplazamiento, BorderLayout.CENTER);
            add(barraNota, BorderLayout.SOUTH);
        }

        private void ejecutarComando(JLabel archivoNota, JPanel barraNota) {
            String linea = historial.comando();
            if (controlador.configurandoDisco()) {
                responderFormato(linea);
                return;
            }
            if (linea.isEmpty()) {
                historial.confirmarComando("");
                historial.mostrarPrompt(controlador.prompt());
                return;
            }
            if (linea.equals("clear")) {
                historial.limpiar();
                historial.mostrarPrompt(controlador.prompt());
                return;
            }
            if (linea.equals("exit")) {
                cerrarTerminal(this);
                return;
            }

            String comando = linea.split("\\s+", 2)[0];
            if (comando.equals("note")) {
                String ruta = linea.substring(comando.length()).strip();
                historial.confirmarComando(linea);
                try {
                    editor.setText(controlador.abrirNota(ruta));
                    editor.setCaretPosition(0);
                    desplazamiento.setViewportView(editor);
                    archivoNota.setText(ruta);
                    archivoNota.setToolTipText(ruta);
                    barraNota.setVisible(true);
                    editor.requestFocusInWindow();
                } catch (IOException error) {
                    historial.mostrar("Error: " + error.getMessage() + "\n\n");
                    historial.mostrarPrompt(controlador.prompt());
                }
                return;
            }
            boolean pideClave = comando.equals("su") || comando.equals("passwd")
                    || comando.equals("useradd") || comando.equals("format");
            historial.confirmarComando(pideClave ? comando : linea);
            String tituloDialogo = switch (comando) {
                case "useradd" -> "Crear usuario";
                case "su" -> "Cambiar de usuario";
                case "passwd" -> "Cambiar contraseña";
                default -> "Sistema de archivos";
            };
            historial.mostrar(controlador.ejecutar(linea,
                    (mensaje, oculta) -> pedirDato(tituloDialogo, mensaje, oculta)) + "\n\n");
            mostrarEntrada();
        }

        private void responderFormato(String linea) {
            List<String> opciones = controlador.opcionesFormato();
            if (!opciones.isEmpty()) {
                historial.cerrarMenu();
                if (!linea.equals("cancelar")) {
                    historial.mostrar("  › " + opciones.get(opcionFormato) + "\n");
                    linea = Integer.toString(opcionFormato + 1);
                }
            } else {
                historial.confirmarComando(controlador.pideClaveFormato() && !linea.equals("cancelar")
                        ? "" : linea);
            }

            historial.mostrar(controlador.ejecutar(linea,
                    (mensaje, oculta) -> pedirDato("Crear disco", mensaje, oculta)) + "\n\n");
            mostrarEntrada();
        }

        private void mostrarEntrada() {
            List<String> opciones = controlador.opcionesFormato();
            if (opciones.isEmpty()) {
                historial.mostrarPrompt(controlador.prompt());
            } else {
                opcionFormato = controlador.opcionInicialFormato();
                historial.mostrarMenu(opciones, opcionFormato);
            }
        }

        private void vincularFlecha(String tecla, String accionNormal, int direccion) {
            String accion = "formato" + tecla;
            historial.getInputMap().put(KeyStroke.getKeyStroke(tecla), accion);
            historial.getActionMap().put(accion, new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent evento) {
                    List<String> opciones = controlador.opcionesFormato();
                    if (opciones.isEmpty()) {
                        historial.getActionMap().get(accionNormal).actionPerformed(evento);
                    } else {
                        opcionFormato = Math.floorMod(opcionFormato + direccion, opciones.size());
                        historial.mostrarMenu(opciones, opcionFormato);
                    }
                }
            });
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
                historial.requestFocusInWindow();
            }
        }
    }

    public void actualizarPromptInicial() {
        activa.historial.limpiar();
        activa.historial.mostrarPrompt(activa.controlador.prompt());
    }

    public String pedirDato(String mensaje, boolean oculta) {
        return pedirDato("Iniciar sesión", mensaje, oculta);
    }

    private String pedirDato(String titulo, String mensaje, boolean oculta) {
        JTextField campo = oculta ? new JPasswordField() : new JTextField();
        campo.setBackground(SUPERFICIE);
        campo.setForeground(TEXTO);
        campo.setCaretColor(ACENTO);
        campo.setSelectionColor(SELECCION);
        campo.setSelectedTextColor(TEXTO);
        campo.setFont(FUENTE_CONSOLA);
        campo.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDE), new EmptyBorder(9, 10, 9, 10)
        ));
        campo.getAccessibleContext().setAccessibleName(mensaje);

        boolean confirmado = mostrarDialogo(titulo, mensaje, campo, "Continuar", "Cancelar") == 0;
        if (campo instanceof JPasswordField contrasena) {
            char[] clave = contrasena.getPassword();
            contrasena.setText("");
            try {
                return confirmado ? new String(clave) : null;
            } finally {
                Arrays.fill(clave, '\0');
            }
        }
        return confirmado ? campo.getText() : null;
    }

    public void mostrarError(String titulo, String mensaje) {
        mostrarDialogo(titulo, mensaje, null, "Aceptar");
    }

    private int mostrarDialogo(String titulo, String mensaje, JTextField campo, String... opciones) {
        JDialog dialogo = new JDialog(this, titulo, true);
        dialogo.setUndecorated(true);
        dialogo.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JLabel encabezado = new JLabel(titulo);
        encabezado.setForeground(TEXTO);
        encabezado.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 19));

        JTextArea descripcion = new JTextArea(mensaje);
        descripcion.setEditable(false);
        descripcion.setFocusable(false);
        descripcion.setOpaque(false);
        descripcion.setForeground(TEXTO);
        descripcion.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        descripcion.setLineWrap(true);
        descripcion.setWrapStyleWord(true);
        descripcion.setSize(360, Short.MAX_VALUE);
        descripcion.setPreferredSize(new Dimension(360, descripcion.getPreferredSize().height));

        JPanel cuerpo = new JPanel(new BorderLayout(0, 10));
        cuerpo.setOpaque(false);
        cuerpo.add(descripcion, BorderLayout.CENTER);
        if (campo != null) {
            cuerpo.add(campo, BorderLayout.SOUTH);
        }

        int[] respuesta = {-1};
        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        acciones.setOpaque(false);
        for (int i = opciones.length - 1; i >= 0; i--) {
            int indice = i;
            JButton boton = crearBoton(opciones[i], opciones[i]);
            boton.addActionListener(evento -> {
                respuesta[0] = indice;
                dialogo.dispose();
            });
            acciones.add(boton);
            if (i == 0) {
                boton.setForeground(ACENTO);
                dialogo.getRootPane().setDefaultButton(boton);
            }
        }
        if (campo != null) {
            campo.addActionListener(evento -> dialogo.getRootPane().getDefaultButton().doClick());
        }

        JPanel tarjeta = new JPanel(new BorderLayout(0, 16));
        tarjeta.setBackground(FONDO);
        tarjeta.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDE),
                new EmptyBorder(19, 20, 17, 20)
        ));
        tarjeta.add(encabezado, BorderLayout.NORTH);
        tarjeta.add(cuerpo, BorderLayout.CENTER);
        tarjeta.add(acciones, BorderLayout.SOUTH);
        dialogo.setContentPane(tarjeta);
        dialogo.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "cancelar");
        dialogo.getRootPane().getActionMap().put("cancelar", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent evento) {
                dialogo.dispose();
            }
        });

        dialogo.pack();
        dialogo.setLocationRelativeTo(this);
        SwingUtilities.invokeLater(() -> {
            if (campo != null) {
                campo.requestFocusInWindow();
            } else {
                dialogo.getRootPane().getDefaultButton().requestFocusInWindow();
            }
        });
        dialogo.setVisible(true);
        return respuesta[0];
    }

    private JPanel crearEncabezado() {
        JLabel titulo = new JLabel("Sistema de archivos");
        titulo.setForeground(TEXTO);
        titulo.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));

        JButton minimizar = crearBoton("−", "Minimizar");
        minimizar.addActionListener(evento -> setState(JFrame.ICONIFIED));

        JButton maximizar = crearBoton("□", "Maximizar");
        maximizar.addActionListener(evento -> alternarMaximizado(maximizar));

        JButton cerrar = crearBoton("×", "Cerrar");
        cerrar.addActionListener(evento ->
                dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));

        for (JButton boton : new JButton[]{minimizar, maximizar, cerrar}) {
            boton.setPreferredSize(new Dimension(34, 32));
            boton.setFont(boton.getFont().deriveFont(Font.BOLD, 16f));
            boton.setBorder(new EmptyBorder(0, 0, 0, 0));
        }
        maximizar.setFont(maximizar.getFont().deriveFont(Font.PLAIN, 12f));

        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        acciones.setOpaque(false);
        acciones.add(minimizar);
        acciones.add(maximizar);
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
            public void mouseClicked(MouseEvent evento) {
                if (SwingUtilities.isLeftMouseButton(evento) && evento.getClickCount() == 2) {
                    alternarMaximizado(maximizar);
                }
            }

            @Override
            public void mousePressed(MouseEvent evento) {
                if (SwingUtilities.isLeftMouseButton(evento) && limitesRestaurados == null) {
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

    private void alternarMaximizado(JButton boton) {
        if (limitesRestaurados == null) {
            limitesRestaurados = getBounds();
            GraphicsConfiguration pantalla = getGraphicsConfiguration();
            Rectangle area = pantalla.getBounds();
            Insets margenes = Toolkit.getDefaultToolkit().getScreenInsets(pantalla);
            setBounds(area.x + margenes.left, area.y + margenes.top,
                    area.width - margenes.left - margenes.right,
                    area.height - margenes.top - margenes.bottom);
        } else {
            setBounds(limitesRestaurados);
            limitesRestaurados = null;
        }

        boolean maximizada = limitesRestaurados != null;
        String accion = maximizada ? "Restaurar tamaño" : "Maximizar";
        boton.setText(maximizada ? "❐" : "□");
        boton.setToolTipText(accion);
        boton.getAccessibleContext().setAccessibleName(accion);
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
