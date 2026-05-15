package com.universidad.gestion.controller;

import com.universidad.gestion.model.Contacto;
import com.universidad.gestion.model.ContactoDAO;
import com.universidad.gestion.view.VentanaPrincipal;

import javax.swing.*;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ContactoController {

    private final VentanaPrincipal vista;
    private final ContactoDAO modelo;
    private ResourceBundle rb;

    private final ExecutorService executorBusqueda;
    private volatile boolean editandoContacto = false;
    private String cedulaOriginalEditar = "";

    public ContactoController(VentanaPrincipal vista, ContactoDAO modelo) {
        this.vista = vista;
        this.modelo = modelo;
        this.executorBusqueda = Executors.newSingleThreadExecutor();

        try {
            this.rb = ResourceBundle.getBundle("i18n.mensajes", new Locale("es"));
        } catch (Exception e) {
            System.err.println("Error al cargar archivo de idiomas.");
        }

        initListeners();
        actualizarTodo();
    }

    private void initListeners() {
        vista.pnlContactos.btnAgregar.addActionListener(e -> guardarContactoConcurrente());
        vista.pnlContactos.btnModificar.addActionListener(e -> modificarContactoSeguro());
        vista.pnlContactos.btnEliminar.addActionListener(e -> eliminarContacto());
        vista.pnlContactos.btnExportar.addActionListener(e -> exportarConProgreso());
        vista.pnlContactos.comboIdiomas.addActionListener(e -> gestionarIdioma());

        vista.itemEliminar.addActionListener(e -> eliminarContacto());
        vista.itemExportar.addActionListener(e -> exportarConProgreso());

        vista.pnlContactos.txtFiltro.addKeyListener(new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                buscarContactosSegundoPlano();
            }
        });

        vista.pnlContactos.tablaContactos.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                seleccionarFila();
            }
        });

        vista.pnlContactos.modeloTabla.addTableModelListener(e -> {
            if (e.getType() == TableModelEvent.UPDATE && e.getColumn() == 4) {
                int fila = e.getFirstRow();
                Boolean nuevoEstado = (Boolean) vista.pnlContactos.modeloTabla.getValueAt(fila, 4);
                String cedula = (String) vista.pnlContactos.modeloTabla.getValueAt(fila, 1);
                actualizarPreferencia(cedula, nuevoEstado);
            }
        });
    }

    private void guardarContactoConcurrente() {
        String ced = vista.pnlContactos.txtCedula.getText().trim();
        String nom = vista.pnlContactos.txtNombre.getText().trim();
        String tel = vista.pnlContactos.txtTelefono.getText().trim();
        String cor = vista.pnlContactos.txtCorreo.getText().trim();

        if (ced.isEmpty() || nom.isEmpty()) {
            mostrarNotificacion("Debe ingresar cédula y nombre.");
            return;
        }

        vista.pnlContactos.btnAgregar.setEnabled(false);

        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                Thread.sleep(300);
                return modelo.existeContacto(ced);
            }

            @Override
            protected void done() {
                try {
                    boolean existe = get();

                    if (existe) {
                        mostrarNotificacion("El contacto ya está registrado.");
                    } else {
                        Contacto nuevo = new Contacto(ced, nom, tel, cor);
                        boolean guardado = modelo.agregarContacto(nuevo);

                        if (guardado) {
                            actualizarTodo();
                            limpiarCampos();
                            mostrarNotificacion("Contacto guardado con éxito.");
                        } else {
                            mostrarNotificacion("No se pudo guardar el contacto.");
                        }
                    }

                } catch (Exception ex) {
                    mostrarNotificacion("Error al validar el contacto.");
                } finally {
                    vista.pnlContactos.btnAgregar.setEnabled(true);
                }
            }
        }.execute();
    }

    private void buscarContactosSegundoPlano() {
        String texto = vista.pnlContactos.txtFiltro.getText().trim();

        executorBusqueda.submit(() -> {
            List<Contacto> resultado = modelo.buscarContactos(texto);

            SwingUtilities.invokeLater(() -> {
                DefaultTableModel dt = vista.pnlContactos.modeloTabla;
                dt.setRowCount(0);

                for (Contacto c : resultado) {
                    dt.addRow(new Object[]{
                            c.getNombre(),
                            c.getCedula(),
                            c.getTelefono(),
                            c.getCorreo(),
                            c.isFavorito()
                    });
                }

                vista.pnlContactos.lblRecuento.setText("RECUENTO CONTACTOS [" + resultado.size() + "]");
            });
        });
    }

    private void exportarConProgreso() {
        vista.pnlContactos.btnExportar.setEnabled(false);

        new SwingWorker<Boolean, Integer>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                for (int i = 0; i <= 100; i += 10) {
                    publish(i);
                    Thread.sleep(100);
                }

                return modelo.exportarCSV("contactos.csv");
            }

            @Override
            protected void process(List<Integer> chunks) {
                int progreso = chunks.get(chunks.size() - 1);

                vista.pnlContactos.barraProgreso.setValue(progreso);
                vista.pnlContactos.barraProgreso.setString(progreso + "% DE EXPORTACIÓN");

                vista.pnlEstadisticas.barraProgresoEst.setValue(progreso);
                vista.pnlEstadisticas.barraProgresoEst.setString(progreso + "% DE EXPORTACIÓN");
            }

            @Override
            protected void done() {
                try {
                    boolean exportado = get();

                    if (exportado) {
                        vista.pnlContactos.barraProgreso.setForeground(new Color(34, 139, 34));
                        vista.pnlEstadisticas.barraProgresoEst.setForeground(new Color(34, 139, 34));
                        mostrarNotificacion("Exportación completada.");
                    } else {
                        mostrarNotificacion("Error al exportar contactos.");
                    }

                } catch (Exception ex) {
                    mostrarNotificacion("Error durante la exportación.");
                } finally {
                    vista.pnlContactos.btnExportar.setEnabled(true);

                    Timer timer = new Timer(1500, e -> {
                        vista.pnlContactos.barraProgreso.setValue(0);
                        vista.pnlContactos.barraProgreso.setString("0% DE EXPORTACIÓN");
                        vista.pnlContactos.barraProgreso.setForeground(new Color(200, 200, 200));

                        vista.pnlEstadisticas.barraProgresoEst.setValue(0);
                        vista.pnlEstadisticas.barraProgresoEst.setString("0% DE EXPORTACIÓN");
                        vista.pnlEstadisticas.barraProgresoEst.setForeground(new Color(230, 230, 230));
                    });

                    timer.setRepeats(false);
                    timer.start();
                }
            }
        }.execute();
    }

    private synchronized void modificarContactoSeguro() {
        if (editandoContacto) {
            mostrarNotificacion("Otro proceso está editando este contacto.");
            return;
        }

        int fila = vista.pnlContactos.tablaContactos.getSelectedRow();

        if (fila == -1) {
            mostrarNotificacion("Seleccione un contacto para modificar.");
            return;
        }

        editandoContacto = true;

        try {
            String ced = vista.pnlContactos.txtCedula.getText().trim();
            String nom = vista.pnlContactos.txtNombre.getText().trim();
            String tel = vista.pnlContactos.txtTelefono.getText().trim();
            String cor = vista.pnlContactos.txtCorreo.getText().trim();

            if (ced.isEmpty() || nom.isEmpty()) {
                mostrarNotificacion("Debe ingresar cédula y nombre.");
                return;
            }

            Contacto actualizado = new Contacto(ced, nom, tel, cor);

            boolean modificado = modelo.modificarContacto(cedulaOriginalEditar, actualizado);

            if (modificado) {
                actualizarTodo();
                limpiarCampos();
                mostrarNotificacion("Contacto modificado con éxito.");
            } else {
                mostrarNotificacion("No se pudo modificar el contacto.");
            }

        } finally {
            editandoContacto = false;
        }
    }

    private void eliminarContacto() {
        int fila = vista.pnlContactos.tablaContactos.getSelectedRow();

        if (fila != -1) {
            int index = vista.pnlContactos.tablaContactos.convertRowIndexToModel(fila);
            String cedula = vista.pnlContactos.modeloTabla.getValueAt(index, 1).toString();

            int confirm = JOptionPane.showConfirmDialog(
                    vista,
                    "¿Seguro que desea eliminar este contacto?",
                    "Confirmar",
                    JOptionPane.YES_NO_OPTION
            );

            if (confirm == JOptionPane.YES_OPTION && modelo.eliminarContacto(cedula)) {
                actualizarTodo();
                limpiarCampos();
                mostrarNotificacion("Contacto eliminado con éxito.");
            }
        }
    }

    private void actualizarPreferencia(String cedula, boolean favorito) {
        modelo.cambiarEstadoFavorito(cedula, favorito);
        actualizarDashboard();

        if (favorito) {
            mostrarNotificacion("Contacto marcado como favorito.");
        } else {
            mostrarNotificacion("Contacto quitado de favoritos.");
        }
    }

    private void actualizarTodo() {
        actualizarTabla(modelo.obtenerTodos());
        actualizarDashboard();
    }

    private void actualizarTabla(List<Contacto> lista) {
        DefaultTableModel dt = vista.pnlContactos.modeloTabla;
        dt.setRowCount(0);

        for (Contacto c : lista) {
            dt.addRow(new Object[]{
                    c.getNombre(),
                    c.getCedula(),
                    c.getTelefono(),
                    c.getCorreo(),
                    c.isFavorito()
            });
        }

        vista.pnlContactos.lblRecuento.setText("RECUENTO CONTACTOS [" + lista.size() + "]");
    }

    private void actualizarDashboard() {
        List<Contacto> lista = modelo.obtenerTodos();
        vista.pnlEstadisticas.setTotalContactos(lista.size());
        vista.pnlEstadisticas.setTotalFavoritos((int) lista.stream().filter(Contacto::isFavorito).count());
    }

    private void seleccionarFila() {
        int fila = vista.pnlContactos.tablaContactos.getSelectedRow();

        if (fila != -1) {
            int index = vista.pnlContactos.tablaContactos.convertRowIndexToModel(fila);

            String nombre = vista.pnlContactos.modeloTabla.getValueAt(index, 0).toString();
            String cedula = vista.pnlContactos.modeloTabla.getValueAt(index, 1).toString();
            String telefono = vista.pnlContactos.modeloTabla.getValueAt(index, 2).toString();
            String correo = vista.pnlContactos.modeloTabla.getValueAt(index, 3).toString();

            vista.pnlContactos.txtNombre.setText(nombre);
            vista.pnlContactos.txtCedula.setText(cedula);
            vista.pnlContactos.txtTelefono.setText(telefono);
            vista.pnlContactos.txtCorreo.setText(correo);

            cedulaOriginalEditar = cedula;
        }
    }

    private void limpiarCampos() {
        vista.pnlContactos.txtCedula.setText("");
        vista.pnlContactos.txtNombre.setText("");
        vista.pnlContactos.txtTelefono.setText("");
        vista.pnlContactos.txtCorreo.setText("");
        vista.pnlContactos.tablaContactos.clearSelection();
        cedulaOriginalEditar = "";
    }

    private void mostrarNotificacion(String mensaje) {
        new Thread(() -> SwingUtilities.invokeLater(() ->
                JOptionPane.showMessageDialog(vista, mensaje)
        )).start();
    }

    private void gestionarIdioma() {
        String seleccion = (String) vista.pnlContactos.comboIdiomas.getSelectedItem();

        Locale locale = switch (seleccion) {
            case "Ingles" -> new Locale("en");
            case "Portugués" -> new Locale("pt");
            default -> new Locale("es");
        };

        try {
            this.rb = ResourceBundle.getBundle("i18n.mensajes", locale);
            aplicarTraducciones();
            actualizarTodo();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void aplicarTraducciones() {
        if (rb == null) return;

        vista.pestañas.setTitleAt(0, rb.getString("tab.gestion"));
        vista.pestañas.setTitleAt(1, rb.getString("tab.estadisticas"));

        vista.pnlContactos.lblTituloDatos.setText(rb.getString("titulo.datos"));
        vista.pnlContactos.lblCedula.setText(rb.getString("label.cedula"));
        vista.pnlContactos.lblNombre.setText(rb.getString("label.nombre"));
        vista.pnlContactos.lblTelefono.setText(rb.getString("label.telefono"));
        vista.pnlContactos.lblCorreo.setText("<html>" + rb.getString("label.correo").replace(" ", "<br>") + "</html>");

        vista.pnlContactos.btnAgregar.setText(rb.getString("btn.guardar"));
        vista.pnlContactos.btnModificar.setText(rb.getString("btn.modificar"));
        vista.pnlContactos.btnEliminar.setText(rb.getString("btn.eliminar"));
        vista.pnlContactos.btnExportar.setText(rb.getString("btn.exportar"));

        vista.pnlContactos.barraProgreso.setString(rb.getString("barra.progreso"));
        vista.pnlEstadisticas.barraProgresoEst.setString(rb.getString("barra.progreso"));

        vista.pnlEstadisticas.actualizarTitulos(
                rb.getString("dashboard.titulo"),
                rb.getString("card.total"),
                rb.getString("card.favoritos")
        );
    }
}