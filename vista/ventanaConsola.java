package vista;

import controlador.ControladorConsola;

import java.awt.BorderLayout;
import java.awt.Font;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

public class VentanaConsola extends JFrame {

    public VentanaConsola(ControladorConsola controlador) {
        super("Sistema de archivos");

        JTextArea historial = new JTextArea(20, 60);
        historial.setEditable(false);

        JTextField entrada = new JTextField();
        Font fuenteConsola = new Font(Font.MONOSPACED, Font.PLAIN, 14);
        historial.setFont(fuenteConsola);
        entrada.setFont(fuenteConsola);

        entrada.addActionListener(evento -> {
            String linea = entrada.getText().trim();
            entrada.setText("");

            if (linea.isEmpty()) {
                return;
            }

            String respuesta = controlador.ejecutar(linea);
            historial.append("> " + linea + "\n");
            historial.append(respuesta + "\n");
            historial.setCaretPosition(historial.getDocument().getLength());
        });

        add(new JScrollPane(historial), BorderLayout.CENTER);
        add(entrada, BorderLayout.SOUTH);

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        pack();
        setLocationRelativeTo(null);
    }
}