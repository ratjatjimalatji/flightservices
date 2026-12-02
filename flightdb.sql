CREATE DATABASE IF NOT EXISTS reservation;
USE reservation;

-- Login accounts. PASSWORD_HASH holds a BCrypt hash ("$2a$10$..."), never a
-- plain password. No users are inserted below: this file is public, so any
-- password in it would be public too. Create accounts with POST /auth/register.
-- IF NOT EXISTS lets you run this statement on its own to add the table to an
-- existing database (see README, "Adding the users table").
CREATE TABLE IF NOT EXISTS users
(
  ID INT NOT NULL AUTO_INCREMENT,
  USERNAME VARCHAR(50) NOT NULL,
  PASSWORD_HASH VARCHAR(100) NOT NULL,
  ENABLED TINYINT(1) NOT NULL DEFAULT 1,
  -- CUSTOMER (default), AGENT (staff) or ADMIN. Make the first admin with:
  --   UPDATE users SET ROLE = 'ADMIN' WHERE USERNAME = 'your-username';
  ROLE VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
  CREATED TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (ID),
  UNIQUE KEY UK_USERS_USERNAME (USERNAME)
);

CREATE TABLE flight
(
  ID INT  NOT NULL AUTO_INCREMENT,
  FLIGHT_NUMBER VARCHAR(20)  NOT NULL, 
  OPERATING_AIRLINES VARCHAR(20)  NOT NULL,
  DEPARTURE_CITY VARCHAR(20)  NOT NULL,
  ARRIVAL_CITY VARCHAR(20)  NOT NULL,
  DATE_OF_DEPARTURE DATE  NOT NULL,
  ESTIMATED_DEPARTURE_TIME TIMESTAMP DEFAULT CURRENT_TIMESTAMP,  
  PRIMARY KEY (ID)
);

CREATE TABLE passenger
(
  ID         INT NOT NULL AUTO_INCREMENT,
  FIRST_NAME       VARCHAR(256),
  LAST_NAME    VARCHAR(256),
  MIDDLE_NAME   VARCHAR(256),
  EMAIL VARCHAR(50),
  PHONE VARCHAR(10),
  -- The account that booked this passenger (NULL for staff-created / sample data).
  USER_ID INT,
  PRIMARY KEY (ID),
  FOREIGN KEY (USER_ID) REFERENCES users(ID) ON DELETE SET NULL
);

CREATE TABLE reservation
(
  ID INT NOT NULL AUTO_INCREMENT,
  CHECKED_IN TINYINT(1),
  NUMBER_OF_BAGS INT,
  PASSENGER_ID INT,
  FLIGHT_ID INT,
  CREATED TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (ID),
  FOREIGN KEY (PASSENGER_ID) REFERENCES passenger(ID) ON DELETE CASCADE,
  FOREIGN KEY (FLIGHT_ID) REFERENCES flight(ID)
);


insert into flight values(1,'AA1','American Airlines','AUS',
'NYC',STR_TO_DATE('02-05-2018', '%m-%d-%Y'),'2018-02-05 03:14:07');

insert into flight values(2,'AA2','American Airlines','AUS',
'NYC',STR_TO_DATE('02-05-2018', '%m-%d-%Y'),'2018-02-05 05:14:07');

insert into flight values(3,'AA3','American Airlines','AUS',
'NYC',STR_TO_DATE('02-05-2018', '%m-%d-%Y'),'2018-02-05 06:14:07');

insert into flight values(4,'SW1','South West','AUS',
'NYC',STR_TO_DATE('02-05-2018', '%m-%d-%Y'),'2018-02-05 07:14:07');

insert into flight values(5,'UA1','United Airlines','NYC',
'DAL',STR_TO_DATE('02-05-2018', '%m-%d-%Y'),'2018-02-05 10:14:07');

insert into flight values(6,'UA1','United Airlines','NYC',
'DAL',STR_TO_DATE('02-05-2018', '%m-%d-%Y'),'2018-02-05 10:14:07');

insert into flight values(7,'SW1','South West','AUS',
'NYC',STR_TO_DATE('02-06-2018', '%m-%d-%Y'),'2018-02-06 07:14:07');

insert into flight values(8,'SW2','South West','AUS',
'NYC',STR_TO_DATE('02-06-2018', '%m-%d-%Y'),'2018-02-06 08:14:07');

insert into flight values(9,'SW3','South West','NYC',
'DAL',STR_TO_DATE('02-06-2018', '%m-%d-%Y'),'2018-02-06 10:14:07');

insert into flight values(10,'UA1','United Airlines','NYC',
'DAL',STR_TO_DATE('02-06-2018', '%m-%d-%Y'),'2018-02-06 10:14:07');


insert into passenger (ID, FIRST_NAME, LAST_NAME, MIDDLE_NAME, EMAIL, PHONE) values
(1, 'John',    'Smith',    'Michael', 'john.smith@example.com',    '5125550101'),
(2, 'Emily',   'Johnson',  NULL,      'emily.johnson@example.com', '5125550102'),
(3, 'Carlos',  'Rivera',   'Antonio', 'carlos.rivera@example.com', '2125550103'),
(4, 'Aisha',   'Khan',     NULL,      'aisha.khan@example.com',    '2125550104'),
(5, 'Thabo',   'Nkosi',    'Sipho',   'thabo.nkosi@example.com',   '2145550105'),
(6, 'Sarah',   'Williams', 'Jane',    'sarah.w@example.com',       '2145550106');


insert into reservation (ID, CHECKED_IN, NUMBER_OF_BAGS, PASSENGER_ID, FLIGHT_ID) values
(1, 1, 2, 1, 1),
(2, 0, 0, 2, 1),
(3, 1, 1, 3, 4),
(4, 0, 0, 4, 5),
(5, 1, 3, 5, 8),
(6, 0, 1, 6, 10);
