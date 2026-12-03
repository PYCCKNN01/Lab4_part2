import billing.Billing;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import repository.SubscriptionRepository;
import service.impl.EmailNotification;
import ui.MainController;

public class TicketServiceApp extends Application {

    //Та же файловая база, что и в консольном Main из ЛР4 ч.1
    private static final String JDBC_URL = "jdbc:h2:./data/ticketservice_db";
    private static final String DB_USER = "sa";
    private static final String DB_PASSWORD = "";

    private Billing billing;

    @Override
    public void init() {
        SubscriptionRepository repository = new SubscriptionRepository(JDBC_URL, DB_USER, DB_PASSWORD);
        repository.initDatabase();
        this.billing = new Billing(new EmailNotification(), repository);
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/main_view.fxml"));
        Parent root = loader.load();

        MainController controller = loader.getController();
        controller.setBilling(billing);

        primaryStage.setTitle("TicketService — Управление подписками");
        primaryStage.setScene(new Scene(root));
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}