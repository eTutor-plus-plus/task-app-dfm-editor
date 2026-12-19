fact Orders {
  amount;
};

dimension Product {
  product -[belongsTo]- category -[partOf]-> department;
  product =[suppliedBy]= supplier -[servedBy]-> department;
  product -[belongsTo]- category (-[optionalLink]-) brand (=[ownedBy]=) company;
};

Orders - Product;
