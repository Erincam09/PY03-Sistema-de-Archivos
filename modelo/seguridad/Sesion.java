package modelo.seguridad;

public class Sesion {

    public Usuario usuario;
    public int idDirActual;      // id del BCA donde esta parado (para pwd y cd)

    public Sesion(Usuario usuario) {
        this.usuario = usuario;
        this.idDirActual = usuario.idHome;   // al entrar empieza en su HOME
    }
}