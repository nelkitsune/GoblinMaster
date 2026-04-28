// ...new file...
package ar.utn.tup.goblinmaster.users;

public class UsernameAlreadyExistsException extends RuntimeException {
    public UsernameAlreadyExistsException() { super(); }
    public UsernameAlreadyExistsException(String msg) { super(msg); }
}

