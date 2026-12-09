fact Sales { profit; };
dimension SalesRepresentative {
  salesRepresentative -> salesRepresentative;
  salesRepresentative (-[supervisor]->) salesRepresentative;
  salesRepresentative - region;
};
Sales - SalesRepresentative;
