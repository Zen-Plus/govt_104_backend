package in.gov.health104.crm.domain;

/**
 * Inventory movement kinds:
 *  STOCK_IN  - received into the center store (+master)
 *  WRITE_OFF - expired / damaged / lost at the store (-master)
 *  ASSIGN    - issued from the store to an ambulance (-master, +ambulance)
 *  RETURN    - returned by an ambulance to the store (+master, -ambulance)
 *  CONSUME   - used on the ambulance, not coming back (-ambulance)
 */
public enum InventoryTxnType { STOCK_IN, WRITE_OFF, ASSIGN, RETURN, CONSUME }
