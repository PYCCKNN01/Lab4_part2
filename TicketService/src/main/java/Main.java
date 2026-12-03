import billing.Billing;
import exception.DuplicateSubscriptionException;
import exception.InvalidSubscriptionException;
import exception.SubscriptionNotFoundException;
import model.CorporateSubscription;
import model.FanZonePass;
import model.PromoCode;
import model.Subscription;
import model.UserSubscription;
import net.datafaker.Faker;
import repository.SubscriptionRepository;
import service.NotificationService;
import service.impl.EmailNotification;
import service.impl.SmsNotification;
import java.util.HashSet;
import java.util.Set;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Main {
    public static void main(String[] args) {
        // !База хранится в локальном файле проекта: ./data/ticketservice_db.mv.db
        SubscriptionRepository repository = new SubscriptionRepository("jdbc:h2:./data/ticketservice_db", "sa", "");
        repository.initDatabase();

        NotificationService emailService = new EmailNotification();
        NotificationService smsService = new SmsNotification();
        Billing billing = new Billing(emailService, repository);

        // !!!!!!!!!!!!!!!!!!!!!!!!!!!! 1. Генерируем 30 пользователей, ТОЛЬКО если база данных еще пуста
        if (billing.getTotalSubscriptionsCount() == 0) {
            generateTestUsers(billing, 30);
        } else {
            System.out.println("[Система] Данные успешно загружены из существующего файла БД H2.");
        }

        // 2. Читаем аналитику из БД через Stream API
        System.out.println("\n=== СТАТИСТИКА ИЗ БАЗЫ ДАННЫХ H2 ===");
        System.out.println("Всего подписок в БД: " + billing.getTotalSubscriptionsCount());
        System.out.println("Общая прогнозируемая выручка: " + billing.calculateTotalRevenue() + " руб.");
        System.out.println("Количество VIP_LOGE подписок: " + billing.countByTier("VIP_LOGE"));

        List<Subscription> vipClients = billing.findVipClients(8000.0);
        System.out.println("VIP-клиентов (чек > 8000 руб.): " + vipClients.size());
        vipClients.stream()
                .limit(5)
                .forEach(sub -> System.out.printf("  * %s [%s] — %.2f руб. (пропусков: %d)%n",
                        sub.getOwnerName(), sub.getTier(), sub.calculateBillingPrice(), sub.getAppliedOptions().size()));

        System.out.println("\nРаспределение по тарифам:");
        Map<String, List<Subscription>> grouped = billing.groupSubscriptionsByTier();
        grouped.forEach((tier, subs) -> System.out.printf("  - Тариф %s: %d чел.%n", tier, subs.size()));

        // 3. Демонстрация оплаты и отправки писем первым трём клиентам из базы
        System.out.println("\n=== ДЕМОНСТРАЦИЯ ОПЛАТЫ И УВЕДОМЛЕНИЙ ===");
        repository.findAllEmails().stream()
                .limit(3)
                .forEach(email -> {
                    try {
                        billing.processPaymentByEmail(email);
                    } catch (SubscriptionNotFoundException e) {
                        System.out.println("[Перехвачено исключение]: " + e.getMessage());
                    }
                });

        // !!!!!!!! Демонстрация СМС
        System.out.println("\n=== ДЕМОНСТРАЦИЯ ОТПРАВКИ СМС ===");
        repository.findAll().stream()
                .limit(3)
                .forEach(sub -> smsService.sendNotification(
                        "Ваш билет на концерт успешно оформлен. Тариф: " + sub.getTier() + ". Ждём вас!",
                        sub.getPhone()));

        // 4. Проверка поиска несуществующего клиента в БД
        System.out.println("\n=== ПРОВЕРКА ПОИСКА НЕСУЩЕСТВУЮЩЕГО КЛИЕНТА ===");
        try {
            billing.processPaymentByEmail("unknown_client@concert.ru");
        } catch (SubscriptionNotFoundException e) {
            System.out.println("[Перехвачено исключение]: " + e.getMessage());
        }

        // 5. Непроверяемые исключения из ЛР3 ч.1
        try {
            new UserSubscription("Тест Ошибки", -500.0, "FAN_ZONE");
        } catch (InvalidSubscriptionException e) {
            System.out.println("[Перехвачено исключение]: " + e.getMessage());
        }
        try {
            new UserSubscription("   ", 500.0, "FAN_ZONE");
        } catch (InvalidSubscriptionException e) {
            System.out.println("[Перехвачено исключение]: " + e.getMessage());
        }

        // 6. Вывод всех записей из базы данных для визуальной проверки
        System.out.println("\n=== ПОЛНЫЙ СПИСОК ПОДПИСОК В БД H2 ===");
        repository.findAll().forEach(System.out::println);
    }

    /**
     * Метод-генератор тестовых пользователей с помощью библиотеки Datafaker.
     */
    private static void generateTestUsers(Billing billing, int count) {
        Faker faker = new Faker(new Locale("ru"));
        Faker emailFaker = new Faker(Locale.ENGLISH);
        String[] tiers = {"DANCE_FLOOR", "FAN_ZONE", "VIP_LOGE"};
        // !Только пропуска, доступные в форме регистрации GUI, и с теми же ценами
        String[] availableOptions = {"Fast Track", "VIP Bar", "Meet & Greet"};
        double[] optionPrices = {500.0, 1500.0, 3000.0};

        for (int i = 0; i < count; i++) {
            String email = i + "_" + emailFaker.internet().emailAddress();
            String name = faker.name().fullName();
            String tier = tiers[faker.random().nextInt(tiers.length)];
            double basePrice = faker.number().randomDouble(2, 1000, 5000);

            Subscription sub;
            if (i % 5 == 0) {
                sub = CorporateSubscription.builder()
                        .ownerName(faker.company().name())
                        .basePrice(basePrice)
                        .tier(tier)
                        .activeLicensesCount(faker.number().numberBetween(2, 15))
                        .build();
            } else {
                sub = UserSubscription.builder()
                        .ownerName(name)
                        .basePrice(basePrice)
                        .tier(tier)
                        .build();

                // !!!!!!!!!!!!!!
                int optionsCount = faker.number().numberBetween(1, 4);
                Set<String> added = new HashSet<>();
                for (int j = 0; j < optionsCount; j++) {
                    int idx = faker.random().nextInt(availableOptions.length);
                    if (added.add(availableOptions[idx])) {
                        sub.addOption(FanZonePass.builder()
                                .name(availableOptions[idx])
                                .price(optionPrices[idx])
                                .build());
                    }
                }

                if (faker.bool().bool()) {
                    sub.setAppliedPromo(PromoCode.builder()
                            .code("FAN" + faker.number().digits(2))
                            .discountPercent(faker.number().numberBetween(10, 30))
                            .build());
                }
            }

            sub.setPhone(faker.phoneNumber().phoneNumber());

            try {
                billing.registerSubscription(email, sub);
            } catch (DuplicateSubscriptionException e) {
                System.err.println("[ОШИБКА РЕГИСТРАЦИИ]: " + e.getMessage());
            }
        }
    }
}