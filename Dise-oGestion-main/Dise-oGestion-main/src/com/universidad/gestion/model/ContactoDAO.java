package com.universidad.gestion.model;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class ContactoDAO {

    private final List<Contacto> listaContactos;
    private final Object lockExportacion = new Object();
    private final Object lockContactos = new Object();

    public ContactoDAO() {
        this.listaContactos = new ArrayList<>();
    }

    public boolean existeContacto(String cedula) {
        synchronized (lockContactos) {
            for (Contacto c : listaContactos) {
                if (c.getCedula().equalsIgnoreCase(cedula.trim())) {
                    return true;
                }
            }
            return false;
        }
    }

    public boolean agregarContacto(Contacto contacto) {
        synchronized (lockContactos) {
            if (contacto != null && !existeContacto(contacto.getCedula())) {
                listaContactos.add(contacto);
                return true;
            }
            return false;
        }
    }

    public List<Contacto> obtenerTodos() {
        synchronized (lockContactos) {
            return new ArrayList<>(listaContactos);
        }
    }

    public boolean eliminarContacto(String cedula) {
        synchronized (lockContactos) {
            return listaContactos.removeIf(c -> c.getCedula().equalsIgnoreCase(cedula.trim()));
        }
    }

    public boolean modificarContacto(String cedulaOriginal, Contacto nuevoContacto) {
        synchronized (lockContactos) {
            for (int i = 0; i < listaContactos.size(); i++) {
                Contacto actual = listaContactos.get(i);

                if (actual.getCedula().equalsIgnoreCase(cedulaOriginal.trim())) {
                    listaContactos.set(i, nuevoContacto);
                    return true;
                }
            }
            return false;
        }
    }

    public void cambiarEstadoFavorito(String cedula, boolean nuevoEstado) {
        synchronized (lockContactos) {
            for (Contacto c : listaContactos) {
                if (c.getCedula().equalsIgnoreCase(cedula.trim())) {
                    c.setFavorito(nuevoEstado);
                    break;
                }
            }
        }
    }

    public List<Contacto> buscarContactos(String texto) {
        synchronized (lockContactos) {
            List<Contacto> resultado = new ArrayList<>();
            String filtro = texto.toLowerCase().trim();

            for (Contacto c : listaContactos) {
                if (c.getNombre().toLowerCase().contains(filtro)
                        || c.getCedula().toLowerCase().contains(filtro)
                        || c.getTelefono().toLowerCase().contains(filtro)
                        || c.getCorreo().toLowerCase().contains(filtro)) {
                    resultado.add(c);
                }
            }

            return resultado;
        }
    }

    public boolean exportarCSV(String nombreArchivo) {
        synchronized (lockExportacion) {
            List<Contacto> copiaSegura = obtenerTodos();

            try (BufferedWriter writer = new BufferedWriter(new FileWriter(nombreArchivo))) {
                writer.write("Cedula,Nombres,Telf,Email,Favorito");
                writer.newLine();

                for (Contacto c : copiaSegura) {
                    writer.write(c.toCSV());
                    writer.newLine();
                }

                return true;
            } catch (IOException e) {
                return false;
            }
        }
    }
}