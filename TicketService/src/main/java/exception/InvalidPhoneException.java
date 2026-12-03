package exception;

import lombok.experimental.StandardException;

// !Непроверяемое исключение для некорректного номера телефона
@StandardException
public class InvalidPhoneException extends RuntimeException {
}