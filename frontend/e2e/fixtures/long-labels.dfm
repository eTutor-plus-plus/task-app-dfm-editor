fact InternationalShipmentTransaction {
  totalShippingCostInEuroCents;
  numberOfHandledContainers;
  {descriptive} responsibleLogisticsCoordinator;
};
dimension destinationHarbourTerminal {
  destinationHarbourTerminal - destinationMetropolitanArea - destinationFederalState - destinationCountryRegion;
  destinationHarbourTerminal - {descriptive} terminalOperatingCompanyName;
};
InternationalShipmentTransaction - destinationHarbourTerminal;
