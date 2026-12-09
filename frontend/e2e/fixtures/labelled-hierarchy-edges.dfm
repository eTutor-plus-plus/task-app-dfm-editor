fact Orders {
  amount;
};

dimension Product {
  product -[belongsTo]- category -[partOf]-> department;
  product =[suppliedBy]= supplier -[servedBy]-> department;
  category (-[optionalLink]-) brand;
  brand (=[ownedBy]=) company;
};

Orders - Product;
