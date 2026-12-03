package vista;

import controlador.ControladorConsola;

import java.awt.BorderLayout;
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
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.Arrays;
import javax.swing.BorderFactory;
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

    public VentanaConsola(ControladorConsola controlador) {
        super("Sistema de archivos");

        // Swing requiere quitar la decoración antes de llamar a pack().
        setUndecorated(true);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent evento) {
                try {
                    controlador.cerrar();
                } catch (IOException error) {
                    JOptionPane.showMessageDialog(VentanaConsola.this, error.getMessage());
                }
            }
        });

        JPanel contenido = new JPanel(new BorderLayout(0, 12));
        contenido.setBackground(FONDO);
        contenido.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDE),
                new EmptyBorder(16, 18, 18, 18)
        ));
        setContentPane(contenido);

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

        JScrollPane desplazamiento = new JScrollPane(historial);
        desplazamiento.setBorder(BorderFactory.createLineBorder(BORDE));
        desplazamiento.getVerticalScrollBar().setUI(new BarraConsolaUI());
        desplazamiento.getVerticalScrollBar().setPreferredSize(new Dimension(12, 0));

        JLabel indicador = new JLabel("›");
        indicador.setForeground(ACENTO);
        indicador.setFont(FUENTE_CONSOLA.deriveFont(Font.BOLD, 22f));

        JTextField entrada = new JTextField();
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
                dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING));
                return;
            }

            String comando = linea.split("\\s+", 2)[0];
            boolean pideClave = comando.equals("su") || comando.equals("passwd")
                    || comando.equals("useradd") || comando.equals("format");
            historial.append("> " + (pideClave ? comando : linea) + "\n");
            historial.append(controlador.ejecutar(linea, this::pedirDato) + "\n\n");
            historial.setCaretPosition(historial.getDocument().getLength());
        });

        contenido.add(crearEncabezado(), BorderLayout.NORTH);
        contenido.add(desplazamiento, BorderLayout.CENTER);
        contenido.add(barraComando, BorderLayout.SOUTH);

        pack();
        setSize(960, 540);
        setLocationRelativeTo(null);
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
        titulo.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 23));

        JButton configuracion = crearBoton("Configuración", "Configuración");
        configuracion.setEnabled(false);

        JButton minimizar = crearBoton("−", "Minimizar");
        minimizar.addActionListener(evento -> setState(JFrame.ICONIFIED));

        JButton cerrar = crearBoton("×", "Cerrar");
        cerrar.addActionListener(evento ->
                dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));

        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        acciones.setOpaque(false);
        acciones.add(configuracion);
        acciones.add(minimizar);
        acciones.add(cerrar);

        JPanel encabezado = new JPanel(new BorderLayout(12, 0));
        encabezado.setOpaque(false);
        encabezado.setBorder(new EmptyBorder(2, 2, 8, 2));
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
