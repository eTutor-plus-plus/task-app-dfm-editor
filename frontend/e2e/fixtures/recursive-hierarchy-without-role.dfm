fact Sales { profit; };
dimension SalesRepresentative {
  salesRepresentative -> salesRepresentative;
  salesRepresentative - region;
};
Sales - SalesRepresentative;
