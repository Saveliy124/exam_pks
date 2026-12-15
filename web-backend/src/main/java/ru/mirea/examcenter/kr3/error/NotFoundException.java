package ru.mirea.examcenter.kr3.error;

/**
 * Сигнал отсутствия запрошенной сущности.
 */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
