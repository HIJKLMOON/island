CREATE TABLE hello_message (
    id BIGINT NOT NULL,
    message VARCHAR(255) NOT NULL,
    PRIMARY KEY (id)
);

INSERT INTO hello_message (id, message) VALUES (1, 'Hello World!');
