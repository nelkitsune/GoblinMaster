// ...new file...
package ar.utn.tup.goblinmaster.users;

public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException() { super(); }
    public UserNotFoundException(String msg) { super(msg); }
}

