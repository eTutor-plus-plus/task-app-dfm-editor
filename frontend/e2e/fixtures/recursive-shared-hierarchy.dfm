fact Sales { profit; };
hierarchy employee {
  employee -[supervisor]-> employee;
  employee - region;
};
dimension employee { {shared} employee; };
dimension manager { manager - {shared} employee; };
Sales -[worker]- employee;
Sales -[manager]- manager;
