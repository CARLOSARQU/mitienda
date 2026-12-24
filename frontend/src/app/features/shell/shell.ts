import { Component, DestroyRef, OnInit, computed, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ShopContextService, ShopRole } from '../../core/shop/shop-context.service';

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly shopContext = inject(ShopContextService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly user = this.auth.currentUser;
  readonly isSuperadmin = computed(() => this.user()?.superadmin === true);
  readonly memberships = this.shopContext.memberships;
  readonly selectedShopId = this.shopContext.selectedShopId;
  readonly selectedMembership = this.shopContext.selectedMembership;

  ngOnInit(): void {
    this.auth
      .me()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        error: () => undefined,
      });

    this.shopContext
      .loadShops()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        error: () => undefined,
      });
  }

  onShopChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    const shopId = Number(value);
    if (Number.isFinite(shopId)) {
      this.shopContext.select(shopId);
    }
  }

  roleLabel(role: ShopRole): string {
    return role === 'OWNER' ? 'Dueño' : 'Vendedor';
  }

  logout(): void {
    this.auth.logout();
    this.shopContext.clear();
    void this.router.navigate(['/login']);
  }
}
