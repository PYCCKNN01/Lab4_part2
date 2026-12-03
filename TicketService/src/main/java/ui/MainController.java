package ui;

import billing.Billing;
import exception.DataAccessException;
import exception.DuplicateSubscriptionException;
import exception.InvalidEmailException;
import exception.InvalidSubscriptionException;
import exception.SubscriptionNotFoundException;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import model.CorporateSubscription;
import model.FanZonePass;
import model.Subscription;
import model.UserSubscription;
import exception.InvalidPhoneException;

import java.util.List;
import java.util.stream.Collectors;

public class MainController {

    @FXML private TableView<Subscription> subscriptionsTable;
    @FXML private TableColumn<Subscription, String> emailCol;
    @FXML private TableColumn<Subscription, String> phoneCol;
    @FXML private TableColumn<Subscription, String> ownerCol;
    @FXML private TableColumn<Subscription, String> typeCol;
    @FXML private TableColumn<Subscription, String> tierCol;
    @FXML private TableColumn<Subscription, Double> priceCol;
    @FXML private TableColumn<Subscription, String> optionsCol;
    @FXML private TableColumn<Subscription, Void> indexCol;
    @FXML private TableColumn<Subscription, String> statusCol;

    @FXML private TextField payEmailField;
    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField ownerField;
    @FXML private ComboBox<String> typeCombo;
    @FXML private ComboBox<String> tierCombo;
    @FXML private TextField priceField;
    @FXML private TextField licensesField;

    @FXML private CheckBox cbFastTrack;
    @FXML private CheckBox cbVipBar;
    @FXML private CheckBox cbMeetGreet;

    @FXML private Label totalClientsLabel;
    @FXML private Label totalRevenueLabel;

    private Billing billing;
    private final ObservableList<Subscription> tableData = FXCollections.observableArrayList();

    public void setBilling(Billing billing) {
        this.billing = billing;
        refreshData();
    }

    @FXML
    public void initialize() {
        // 1. Настройка выпадающих списков
        typeCombo.setItems(FXCollections.observableArrayList("USER", "CORPORATE"));
        typeCombo.setValue("USER");

        // !Тарифы концерта вместо BASIC/STANDARD/PREMIUM
        tierCombo.setItems(FXCollections.observableArrayList("DANCE_FLOOR", "FAN_ZONE", "VIP_LOGE"));
        tierCombo.setValue("FAN_ZONE");

        // Активация поля лицензий только для CORPORATE
        typeCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            boolean isCorp = "CORPORATE".equals(newVal);
            licensesField.setDisable(!isCorp);
            if (!isCorp) licensesField.setText("1");
        });

        // При клике по строке таблицы подставляем Email в поле оплаты
        subscriptionsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldSel, newSel) -> {
            if (newSel != null && newSel.getEmail() != null) {
                payEmailField.setText(newSel.getEmail());
            }
        });

        // 2. Настройка колонок TableView
        emailCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEmail()));
        phoneCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPhone()));
        ownerCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getOwnerName()));
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue() instanceof CorporateSubscription ? "Корпоративная" : "Личная"));
        tierCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTier()));
        priceCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().calculateBillingPrice()));

        optionsCol.setCellValueFactory(c -> {
            // !Пропуска FanZonePass вместо опций стриминга
            List<FanZonePass> opts = c.getValue().getAppliedOptions();
            String text = (opts == null || opts.isEmpty())
                    ? "—"
                    : opts.stream().map(FanZonePass::getName).collect(Collectors.joining(", "));
            return new SimpleStringProperty(text);
        });

        // !!!!!Нумерация строк
        indexCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(String.valueOf(getIndex() + 1));
                }
            }
        });

        // !!!!!Колонка статуса оплаты (с подсветкой цветом)
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().isPaid() ? "Оплачено" : "Не оплачено"));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(status);
                    if ("Оплачено".equals(status)) {
                        setStyle("-fx-text-fill:#2e7d32;-fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill:#c62828;");
                    }
                }
            }
        });

        subscriptionsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        subscriptionsTable.setItems(tableData);
    }

    @FXML
    private void handleRegister() {
        try {
            String email = emailField.getText().trim();
            if (email.isEmpty()) {
                throw new InvalidSubscriptionException("Email клиента не может быть пустым!");
            }
            String phone = phoneField.getText().trim();
            // !Телефон
            if (phone.isEmpty()) {
                throw new InvalidPhoneException("Телефон клиента не может быть пустым!");
            }
            String owner = ownerField.getText().trim();
            String type = typeCombo.getValue();
            String tier = tierCombo.getValue();
            double basePrice = Double.parseDouble(priceField.getText().trim());

            Subscription sub;
            if ("CORPORATE".equals(type)) {
                int licenses = Integer.parseInt(licensesField.getText().trim());
                sub = new CorporateSubscription(owner, basePrice, tier, licenses);
            } else {
                sub = new UserSubscription(owner, basePrice, tier);
            }
            // !Телефон задаём сеттером: в наших конструкторах его нет
            sub.setPhone(phone);

            // !Концертные пропуска с фиксированными ценами
            if (cbFastTrack.isSelected()) sub.addOption(new FanZonePass("Fast Track", 500.0));
            if (cbVipBar.isSelected()) sub.addOption(new FanZonePass("VIP Bar", 1500.0));
            if (cbMeetGreet.isSelected()) sub.addOption(new FanZonePass("Meet & Greet", 3000.0));

            billing.registerSubscription(email, sub);
            clearForm();
            refreshData();
            showAlert(Alert.AlertType.INFORMATION, "Успех",
                    "Подписка для " + email + " успешно зарегистрирована!");
        } catch (NumberFormatException e) {
            showAlert(Alert.AlertType.WARNING, "Ошибка ввода",
                    "Проверьте корректность чисел (цена и количество лицензий).");
        } catch (DuplicateSubscriptionException e) {
            // !Наш Billing проверяет дубликаты и бросает проверяемое исключение
            showAlert(Alert.AlertType.WARNING, "Дубликат email", e.getMessage());
        } catch (InvalidSubscriptionException | InvalidEmailException | InvalidPhoneException | DataAccessException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка регистрации", e.getMessage());
        } catch (IllegalArgumentException e) {
            // !Наш CorporateSubscription бросает IllegalArgumentException при лицензиях меньше 1
            showAlert(Alert.AlertType.WARNING, "Ошибка ввода", e.getMessage());
        }

    }

    @FXML
    private void handlePay() {
        try {
            String email = payEmailField.getText().trim();
            if (email.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Внимание",
                        "Выберите клиента в таблице или введите Email.");
                return;
            }
            billing.processPaymentByEmail(email);
            refreshData();
            showAlert(Alert.AlertType.INFORMATION, "Оплата проведена",
                    "Оплата для " + email + " успешно выполнена. Уведомление отправлено!");
        } catch (SubscriptionNotFoundException | DataAccessException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка оплаты", e.getMessage());
        }


    }

    private void refreshData() {
        if (billing == null) return;
        tableData.setAll(billing.getAllSubscriptions());
        totalClientsLabel.setText("Активных клиентов: " + billing.getTotalSubscriptionsCount());
        totalRevenueLabel.setText(String.format("Прогнозируемая выручка: %.2f руб.", billing.calculateTotalRevenue()));
    }

    private void clearForm() {
        emailField.clear();
        phoneField.clear();
        ownerField.clear();
        priceField.clear();
        licensesField.setText("1");
        cbFastTrack.setSelected(false);
        cbVipBar.setSelected(false);
        cbMeetGreet.setSelected(false);
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}