export interface Category {
  categoryId: number;
  categoryName: string;
}

export interface Supply {
  supplyId: number;
  supplyName: string;
  categoryID: number;
  categoryName: string;
  status: "AVAILABLE" | "ON_LOAN";
  activeLoanId: number | null;
  dueAt: string | null;
  overdue: boolean;
}

export interface SupplyFilters {
  nameMatch?: string;
  supplyName?: string;
  categoryID?: string | number;
}

export interface HistoryFilters {
  supplyID?: string | number;
  supplyName?: string;
  borrowerName?: string;
  borrowedFrom?: string;
  borrowedTo?: string;
  returnedFrom?: string;
  returnedTo?: string;
  status?: string;
}

export interface HistoryItem {
  loanID: number;
  supplyId: number;
  supplyName: string;
  borrowerName: string;
  borrow_at: string;
  status: "ON_LOAN" | "OVERDUE" | "RETURNED";
  return_at: string | null;
}

export interface HistoryResult {
  items: HistoryItem[];
  hasNext: boolean;
}

export interface RegisterResult { supplyID: number; }
export interface ModifyResult { supplyID: number; supplyName: string; categoryID: number; }
export interface BorrowResult { loanID: number; borrowStartDate: string; expectedReturnDate: string; }
export interface ReturnResult { loanID: number; returnDate: string; }
