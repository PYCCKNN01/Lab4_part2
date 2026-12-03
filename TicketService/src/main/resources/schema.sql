-- Основная таблица подписок (билетов на концерт)
CREATE TABLE IF NOT EXISTS subscriptions (
                                             email VARCHAR(255) PRIMARY KEY,
    phone VARCHAR(50),
    owner_name VARCHAR(255) NOT NULL,
    sub_type VARCHAR(50) NOT NULL,
    tier VARCHAR(50) NOT NULL,
    base_price DOUBLE NOT NULL,
    licenses_count INT DEFAULT 1,
    promo_code VARCHAR(100),
    promo_discount DOUBLE DEFAULT 0.0,
    paid BOOLEAN DEFAULT FALSE
    );

-- !Миграция для уже существующей базы: колонка добавится, только если её ещё нет
ALTER TABLE subscriptions ADD COLUMN IF NOT EXISTS paid BOOLEAN DEFAULT FALSE;

-- Таблица подключённых пропусков (связь «один ко многим»)
CREATE TABLE IF NOT EXISTS subscription_options (
                                                    id INT AUTO_INCREMENT PRIMARY KEY,
                                                    subscription_email VARCHAR(255) NOT NULL,
    option_name VARCHAR(255) NOT NULL,
    option_price DOUBLE NOT NULL,
    FOREIGN KEY (subscription_email) REFERENCES subscriptions(email) ON DELETE CASCADE
    );