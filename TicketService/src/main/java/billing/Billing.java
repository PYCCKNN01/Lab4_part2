package billing;

import exception.DuplicateSubscriptionException;
import exception.InvalidEmailException;
import exception.SubscriptionNotFoundException;
import lombok.RequiredArgsConstructor;
import model.Subscription;
import repository.SubscriptionRepository;
import service.NotificationService;
import exception.InvalidPhoneException;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Сервисный слой.
 * Работает с базой данных H2 через репозиторий (паттерн Repository + Dependency Injection).
 */
@RequiredArgsConstructor
public class Billing {
    // Внедрение зависимости
    private final NotificationService notificationService;
    private final SubscriptionRepository repository;

    // Регулярное выражение для простой проверки Email
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@(.+)$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[0-9\\s()\\-]{10,20}$");

    /**
     * Регистрация нового билета в базе данных.
     * Выбрасывает DuplicateSubscriptionException, если email уже занят.
     */
    public void registerSubscription(String email, Subscription sub) throws DuplicateSubscriptionException {
        // Проверка формата email (Непроверяемое исключение)
        if (email == null || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new InvalidEmailException("Некорректный формат email: " + email);
        }
        // !Проверка формата телефона (Непроверяемое исключение)
        validatePhone(sub.getPhone());
        // Проверка на дубликат (Проверяемое исключение)
        if (repository.findByEmail(email) != null) {
            throw new DuplicateSubscriptionException("Пользователь с email " + email + " уже зарегистрирован в системе!");
        }
        // Сохранение в базу данных
        repository.save(email, sub);
    }

    // !Телефон в модели опциональный, но если он задан — формат проверяется строго
    private void validatePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return;
        }
        if (!PHONE_PATTERN.matcher(phone).matches()) {
            throw new InvalidPhoneException("Некорректный формат телефона: " + phone);
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() != 11 || !(digits.startsWith("7") || digits.startsWith("8"))) {
            throw new InvalidPhoneException("Номер должен содержать 11 цифр и начинаться с 7 или 8: " + phone);
        }
    }

    /**
     * Проведение оплаты по Email.
     * Выбрасывает SubscriptionNotFoundException, если пользователя нет в базе.
     */
    public void processPaymentByEmail(String email) throws SubscriptionNotFoundException {
        Subscription sub = repository.findByEmail(email);
        if (sub == null) {
            throw new SubscriptionNotFoundException("Пользователь с email " + email + " не найден в базе!");
        }
        double finalPrice = sub.calculateBillingPrice();
        // !Отмечаем счёт оплаченным и сохраняем статус в БД
        sub.setPaid(true);
        repository.save(email, sub);
        String message = "Оплата прошла успешно. Списано: " + finalPrice + " руб. за " + sub.getOwnerName();
        notificationService.sendNotification(message, email);
    }

    /**
     * Количество записей в базе данных.
     */
    public long getTotalSubscriptionsCount() {
        return repository.findAll().size();
    }

    // 1. Поиск VIP-клиентов с чеком выше заданной суммы (Stream API)
    public List<Subscription> findVipClients(double minAmount) {
        return repository.findAll().stream()
                .filter(sub -> sub.calculateBillingPrice() > minAmount)
                .toList();
    }

    // 2. Агрегация общей выручки по всей базе (Stream API + ссылка на метод)
    public double calculateTotalRevenue() {
        double total = repository.findAll().stream()
                .mapToDouble(Subscription::calculateBillingPrice)
                .sum();
        return Math.round(total * 100.0) / 100.0;
    }

    // 3. Подсчет количества подписок определенного тарифа (Stream API)
    public long countByTier(String tier) {
        return repository.findAll().stream()
                .filter(sub -> sub.getTier().equalsIgnoreCase(tier))
                .count();
    }

    // 4. Группировка клиентов по тарифам (Collectors.groupingBy)
    public Map<String, List<Subscription>> groupSubscriptionsByTier() {
        return repository.findAll().stream()
                .collect(Collectors.groupingBy(Subscription::getTier));
    }

    /**
     * !!!!!!!!!!!!!!!!!!Возвращает все подписки для отображения в интерфейсе.
     */
    public List<Subscription> getAllSubscriptions() {
        return repository.findAll();
    }
}